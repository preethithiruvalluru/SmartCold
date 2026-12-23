package com.smartcold;

import java.io.Console;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Starting point of the backend. */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class SmartColdApplication {

    public static void main(String[] args) {
        askIfMissing("SMARTCOLD_DB_PASSWORD", "Database password for smartcold_app: ");
        if (System.getenv("SMARTCOLD_MAIL_USERNAME") != null) {
            askIfMissing("SMARTCOLD_MAIL_PASSWORD", "App password of the alert mailbox (Enter = no emails): ");
        }
        askIfMissing("ANTHROPIC_API_KEY", "Claude API key for the chatbot (Enter = continue without a key): ");
        SpringApplication.run(SmartColdApplication.class, args);
    }

    /** Lets you type a password or key (hidden) instead of saving it in a file. */
    private static void askIfMissing(String name, String question) {
        if (System.getenv(name) != null) {
            return;
        }
        Console console = System.console();
        if (console == null) {
            return;
        }
        char[] typed = console.readPassword(question);
        if (typed != null) {
            System.setProperty(name, new String(typed));
        }
    }
}
