package io.youfy.queue;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.util.*;
import java.util.concurrent.*;

final class QueueEvents implements AutoCloseable {
    record Event(UUID generation, long sequence, QueueRepository.Task task) {}
    private record Message(String kind, Event data) {}
    private record Subscriber(SseEmitter emitter, BlockingQueue<Message> messages) {}
    private final Set<Subscriber> subscribers = ConcurrentHashMap.newKeySet();
    private final ExecutorService senders = Executors.newVirtualThreadPerTaskExecutor();

    SseEmitter subscribe(UUID generation, long sequence) {
        if (subscribers.size() >= 16) throw new RejectedExecutionException();
        var emitter = new SseEmitter(0L);
        var subscriber = new Subscriber(emitter, new ArrayBlockingQueue<>(64));
        subscriber.messages().add(new Message("ready", new Event(generation, sequence, null)));
        subscribers.add(subscriber);
        emitter.onCompletion(() -> subscribers.remove(subscriber));
        emitter.onError(error -> subscribers.remove(subscriber));
        emitter.onTimeout(() -> subscribers.remove(subscriber));
        senders.execute(() -> send(subscriber));
        return emitter;
    }

    void publish(String kind, Event event) {
        for (var subscriber : subscribers) {
            if (!subscriber.messages().offer(new Message(kind, event))) {
                subscribers.remove(subscriber);
                senders.execute(subscriber.emitter()::complete);
            }
        }
    }

    private void send(Subscriber subscriber) {
        try {
            while (subscribers.contains(subscriber)) {
                var message = subscriber.messages().poll(15, TimeUnit.SECONDS);
                if (message == null) subscriber.emitter().send(SseEmitter.event().comment("heartbeat"));
                else {
                    var data = message.data();
                    subscriber.emitter().send(SseEmitter.event().name(message.kind())
                        .id(data.generation() + ":" + data.sequence()).data(data));
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException | IllegalStateException ignored) {
            // The client obtains a fresh snapshot after reconnecting.
        } finally {
            subscribers.remove(subscriber);
            subscriber.emitter().complete();
        }
    }

    @Override public void close() {
        var closing = List.copyOf(subscribers);
        subscribers.clear();
        closing.forEach(subscriber -> subscriber.emitter().complete());
        senders.shutdownNow();
    }
}
