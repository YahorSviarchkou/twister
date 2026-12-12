package com.twister.persistence.shared.transaction;

import java.time.Duration;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;

/**
 * Wraps the transaction manager of the app in a {@link SerialTransactionManager}, only for an app that sets {@value
 * #LOCK_TIMEOUT}: how long a read-write transaction waits for the one before it. Meant for SQLite; a database with
 * many writers does not set it.
 *
 * <p>The wrapped manager also validates joined transactions: read-write code that joins a read-only transaction would
 * write without the lock, so it fails before any SQL runs.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(SerialTransactionsConfiguration.LOCK_TIMEOUT)
public class SerialTransactionsConfiguration {

    static final String LOCK_TIMEOUT = "twister.transactions.lock-timeout";

    // Static, so that it does not create this configuration early; a post-processor, so that every user of the
    // manager, Spring Data repositories included, gets the wrapper.
    @Bean
    public static BeanPostProcessor serialTransactions(Environment environment) {
        Duration timeout =
                Binder.get(environment).bind(LOCK_TIMEOUT, Duration.class).get();
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (!(bean instanceof PlatformTransactionManager manager) || bean instanceof SerialTransactionManager) {
                    return bean;
                }
                if (manager instanceof AbstractPlatformTransactionManager validated) {
                    validated.setValidateExistingTransaction(true);
                }
                return new SerialTransactionManager(manager, timeout);
            }
        };
    }
}
