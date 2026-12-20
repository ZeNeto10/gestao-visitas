package br.com.zeneto.api.auth.controller;

import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Simula clientes com IPs diferentes, para um teste não consumir o limite de login de outro. */
final class LoginClients {

    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    private LoginClients() {
    }

    static String uniqueIp() {
        int next = SEQUENCE.incrementAndGet();
        return "10.0.%d.%d".formatted(next / 250, next % 250 + 1);
    }

    static RequestPostProcessor from(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
