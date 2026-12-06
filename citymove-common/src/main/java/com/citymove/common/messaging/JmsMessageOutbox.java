package com.citymove.common.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jms.Destination;
import javax.jms.JMSException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * File mémoire bornée (1 000 messages) qui réessaie les envois JMS sans bloquer TCP/CORBA.
 * Les messages en attente sont perdus à l'arrêt brutal de la JVM; une réponse d'envoi
 * ambiguë peut provoquer une redélivrance, le transport JMS ne fournissant pas ici
 * d'idempotence applicative.
 */
public final class JmsMessageOutbox implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger(JmsMessageOutbox.class);
    private static final int CAPACITY = 1000;
    private static final long INITIAL_DELAY_MS = 500L;
    private static final long MAX_DELAY_MS = 30000L;

    private final JmsJndiConnection jms;
    private final BlockingQueue<PendingMessage> messages = new ArrayBlockingQueue<PendingMessage>(CAPACITY);
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final AtomicInteger pending = new AtomicInteger();
    private final Thread worker;

    public JmsMessageOutbox(JmsJndiConnection jms, String threadName) {
        if (jms == null) throw new IllegalArgumentException("La connexion JMS est obligatoire.");
        this.jms = jms;
        worker = new Thread(this::dispatch, threadName);
        worker.setDaemon(true);
        worker.start();
    }

    public synchronized void enqueue(Destination destination, String text) throws JMSException {
        if (destination == null || text == null) throw new IllegalArgumentException("Destination et message obligatoires.");
        if (!running.get()) {
            throw new JMSException("Outbox JMS indisponible ou pleine; message non mis en file.");
        }
        if (pending.get() >= CAPACITY) {
            throw new JMSException("Outbox JMS indisponible ou pleine; message non mis en file.");
        }
        pending.incrementAndGet();
        if (!messages.offer(new PendingMessage(destination, text))) {
            pending.decrementAndGet();
            throw new JMSException("Outbox JMS indisponible ou pleine; message non mis en file.");
        }
    }

    /** Nombre de messages en file ou en cours de publication, utile au suivi et aux tests. */
    public int pendingCount() {
        return pending.get();
    }

    @Override
    public synchronized void close() {
        if (!running.compareAndSet(true, false)) return;
        long deadline = System.currentTimeMillis() + 1000L;
        while (pending.get() > 0 && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(25L);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        worker.interrupt();
        try {
            worker.join(1000L);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        int discarded = pending.get();
        if (discarded > 0) LOGGER.error("Arrêt avec {} message(s) JMS en attente; l'outbox est en mémoire.", discarded);
    }

    private void dispatch() {
        while (running.get() || !messages.isEmpty()) {
            PendingMessage message;
            try {
                message = messages.poll(250L, TimeUnit.MILLISECONDS);
            } catch (InterruptedException ex) {
                if (!running.get() && messages.isEmpty()) break;
                continue;
            }
            if (message == null) {
                if (!running.get()) break;
                continue;
            }

            long delay = INITIAL_DELAY_MS;
            while (running.get() || !Thread.currentThread().isInterrupted()) {
                try {
                    jms.send(message.destination, message.text);
                    pending.decrementAndGet();
                    break;
                } catch (JMSException ex) {
                    if (!running.get()) {
                        break;
                    }
                    LOGGER.error("Échec d'envoi JMS; nouvel essai dans {} ms.", delay, ex);
                    try {
                        Thread.sleep(delay);
                    } catch (InterruptedException interrupted) {
                        if (!running.get()) break;
                    }
                    delay = Math.min(MAX_DELAY_MS, delay * 2L);
                }
            }
        }
    }

    private static final class PendingMessage {
        private final Destination destination;
        private final String text;
        private PendingMessage(Destination destination, String text) {
            this.destination = destination;
            this.text = text;
        }
    }
}
