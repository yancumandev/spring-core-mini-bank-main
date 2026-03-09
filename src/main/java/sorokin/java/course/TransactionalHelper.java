package sorokin.java.course;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.springframework.stereotype.Component;

import java.util.function.Consumer;
import java.util.function.Function;

@Component
public class TransactionalHelper {

    private final SessionFactory sessionFactory;

    public TransactionalHelper(SessionFactory sessionFactory) {
        this.sessionFactory = sessionFactory;
    }

    // Для операций БЕЗ результата (deposit/withdraw/transfer)
    public void runInTransactional(Consumer<Session> action) {
        executeInTransactional(session -> {
            action.accept(session);
            return null;
        });
    }

    // Для операций С результатом (create/get/list)
    public <T> T executeInTransactional(Function<Session, T> action) {
        Session session = sessionFactory.getCurrentSession(); //  откуда блять я возьму сессию  ?   если я ее не открыл ?
        Transaction transaction = session.getTransaction();
        if (transaction.isActive()) {  // если транзакция начата - это я понимаю
            return action.apply(session); // что блять за аплай что он делает
        }
        try {
            transaction.begin(); // запускаем транзакцию
            T result = action.apply(session);
            transaction.commit(); // вносим изменения
            return result;
        } catch (Exception e) { // если произошла ошибка
            if (transaction.isActive()) { // и транзакция активна
                transaction.rollback();     // откатываемся
            }
            throw e; // выбрасываем исключение
        } finally {
            session.close(); // блять почему мы закрываем то тут ?   и где блять она открывается и через что если нет open session
        }
    }


}
