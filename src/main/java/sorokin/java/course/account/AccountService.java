package sorokin.java.course.account;

import org.springframework.stereotype.Component;
import sorokin.java.course.TransactionalHelper;
import sorokin.java.course.account.Account;
import sorokin.java.course.user.User;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class AccountService {

    private final AccountProperties accountProperties;
    private final TransactionalHelper transactionalHelper;

    public AccountService(AccountProperties accountProperties, TransactionalHelper transactionalHelper) {
        this.accountProperties = accountProperties;
        this.transactionalHelper = transactionalHelper;
    }

    public Account createAccount(Integer userId) {
        validatePositiveId(userId, "user id");

        return transactionalHelper.executeInTransactional(session -> {
            User user = session.get(User.class, userId);
            if (user == null) {
                throw new IllegalArgumentException("user with id=%d not found".formatted(userId));
            }

            Account newAccount = new Account(user, (double) accountProperties.getDefaultAmount());
            session.persist(newAccount);
            return newAccount;
        });
    }

    public Account createAccount(User user) {
        if (user == null) {
            throw new IllegalArgumentException("user must not be null");
        }

        return transactionalHelper.executeInTransactional(session -> {
            Account newAccount = new Account(user, (double) accountProperties.getDefaultAmount());
            session.persist(newAccount);
            return newAccount;
        });
    }

    public Optional<Account> findAccountById(Integer id) {
        return transactionalHelper.executeInTransactional(session ->
                Optional.ofNullable(session.get(Account.class, id))
        );
    }

    public List<Account> getUserAccounts(Integer userId) {
        return transactionalHelper.executeInTransactional(session ->
                session.createQuery(
                        "select a from Account a where a.user.id = :uid",
                        Account.class
                ).setParameter("uid", userId).list()
        );
    }

    public void withdraw(Integer fromAccountId, Integer amount) {
        validatePositiveId(fromAccountId, "account id");
        validatePositiveAmount(amount);

        transactionalHelper.runInTransactional(session -> {
            Account acc = session.get(Account.class, fromAccountId);
            if (acc == null) {
                throw new IllegalArgumentException("такого аккаунта нет с ID %d".formatted(fromAccountId));
            }
            if (acc.getMoneyAmount() < amount) {
                throw new IllegalArgumentException("недостаточно средств на аккаунте");
            }
            acc.setMoneyAmount(acc.getMoneyAmount() - amount);
        });
    }

    public void deposit(Integer toAccountId, Integer amount) {
        validatePositiveId(toAccountId, "account id");
        validatePositiveAmount(amount);
        transactionalHelper.runInTransactional(session -> {
            Account acc = session.get(Account.class, toAccountId);
            if (acc == null) {
                throw new IllegalArgumentException("не найден аккаунт с ID %s".formatted(toAccountId));
            }
            acc.setMoneyAmount(acc.getMoneyAmount() + amount);
        });
    }

    public Account closeAccount(Integer accountId) {
        validatePositiveId(accountId, "account id");

        return transactionalHelper.executeInTransactional(session -> {
            Account toDrop = session.get(Account.class, accountId);
            if (toDrop == null) {
                throw new IllegalArgumentException("такого аккаунта c ID: %s нет".formatted(accountId));
            }

            Long userId = toDrop.getUser().getId();

            List<Account> accounts = session.createQuery(
                    "select a from Account a where a.user.id = :uid",
                    Account.class
            ).setParameter("uid", userId).list();

            if (accounts.size() == 1) {
                throw new IllegalArgumentException("не можешь закрыть аккаунт так как он один !");
            }

            Account target = accounts.stream()
                    .filter(a -> !a.getId().equals(accountId))
                    .findFirst()
                    .orElseThrow();

            target.setMoneyAmount(target.getMoneyAmount() + toDrop.getMoneyAmount());
            session.remove(toDrop); // удаляем закрытый
            return toDrop;
        });
    }

    public void transfer(int fromAccountId, int toAccountId, int amount) {
        validatePositiveId(fromAccountId, "source account id");
        validatePositiveId(toAccountId, "target account id");

        validatePositiveAmount(amount);
        if (fromAccountId == toAccountId) {
            throw new IllegalArgumentException("source and target account id must be different");
        }

        transactionalHelper.runInTransactional(session -> {
            Account acc1 = session.get(Account.class, fromAccountId);
            Account acc2 = session.get(Account.class, toAccountId);

            if (acc1 == null) throw new IllegalArgumentException("такого аккаунта с id = %d НЕТ".formatted(fromAccountId));
            if (acc2 == null) throw new IllegalArgumentException("такого аккаунта с id = %d НЕТ".formatted(toAccountId));

            if (acc1.getMoneyAmount() < amount) {
                throw new IllegalArgumentException("недостаточно средств  Ваш баланс %.2f".formatted(acc1.getMoneyAmount()));
            }

            double totalAmountToDeposit;
            if (!acc1.getUser().getId().equals(acc2.getUser().getId())) {
                BigDecimal amountBd = BigDecimal.valueOf(amount);
                BigDecimal commissionRate = BigDecimal.valueOf(accountProperties.getTransferCommission());

                BigDecimal commission = amountBd.multiply(commissionRate);
                BigDecimal total = amountBd.subtract(commission).setScale(2, RoundingMode.HALF_UP);
                totalAmountToDeposit = total.doubleValue();
            } else {
                totalAmountToDeposit = amount;
            }

            acc1.setMoneyAmount(acc1.getMoneyAmount() - amount);
            acc2.setMoneyAmount(acc2.getMoneyAmount() + totalAmountToDeposit);
        });
    }

    private void validatePositiveId(Integer id, String fieldName) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(fieldName + " must be > 0");
        }
    }

    private void validatePositiveAmount(Integer amount) {
        if (amount == null || amount <= 0) {
            throw new IllegalArgumentException("amount must be > 0");
        }
    }
}
