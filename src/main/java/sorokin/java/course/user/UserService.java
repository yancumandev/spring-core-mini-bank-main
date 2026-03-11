package sorokin.java.course.user;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.springframework.stereotype.Component;
import sorokin.java.course.TransactionalHelper;
import sorokin.java.course.account.AccountService;

import java.util.*;

@Component
public class UserService {

    private final AccountService accountService;
    private final TransactionalHelper transactionalHelper;

    public UserService(AccountService accountService, TransactionalHelper transactionalHelper, SessionFactory sessionFactory) {
        this.accountService = accountService;
        this.transactionalHelper = transactionalHelper;
    }

    public User createUser(String login) {
        String normalizedLogin = validateLogin(login);

        Optional<User> UserNameBusy = findUserByLogin(normalizedLogin);
        if (UserNameBusy.isPresent()) {
            throw new IllegalArgumentException("login already exists: " + normalizedLogin);
        }

        return transactionalHelper.executeInTransactional(session -> {
            User NewUser = new User(normalizedLogin);
            session.persist(NewUser);
            var account = accountService.createAccount(NewUser);
            NewUser.getAccountList().add(account);
            return NewUser;
        });
    }

    public Optional<User> findUserByLogin(String login) {
        return transactionalHelper.executeInTransactional(session ->
                session.createQuery(
                                "select u from User u where u.login = :login",
                                User.class
                        )
                        .setParameter("login", login)
                        .uniqueResultOptional()
        );
    }

    public Optional<User> findUserById(Long id) {
        return transactionalHelper.executeInTransactional(session ->
                Optional.ofNullable(session.get(User.class, id))
        );
    }

    public List<User> findAll() {
        return transactionalHelper.executeInTransactional(session ->
                session.createQuery("""
                        select distinct u
                        from User u
                        left join fetch u.accountList
                        """, User.class).list()
        );
    }

    private String validateLogin(String login) {
        if (login == null || login.isBlank()) {
            throw new IllegalArgumentException("login must not be blank");
        }
        return login.trim();
    }
}
