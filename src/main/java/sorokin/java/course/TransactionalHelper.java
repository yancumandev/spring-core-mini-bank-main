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

    public void runInTransactional(Consumer<Session> action) {
        executeInTransactional(session -> {
            action.accept(session);
            return null;
        });
    }

    public <T> T executeInTransactional(Function<Session, T> action) {
        Session session = sessionFactory.getCurrentSession();
        Transaction transaction = session.getTransaction();
        if (transaction.isActive()) {
            return action.apply(session);
        }
        try {
            transaction.begin();
            T result = action.apply(session);
            transaction.commit();
            return result;
        } catch (Exception e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            throw e;
        } finally {
            session.close();
        }
    }


}
