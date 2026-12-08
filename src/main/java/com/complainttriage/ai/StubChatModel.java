package com.complainttriage.ai;

import java.util.ArrayList;
import java.util.List;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Model client that returns fixed replies instead of calling a model: one reply per call,
 * the last one repeated. Used in unit tests and, in the {@code chaos} profile, to demonstrate the fallback.
 */
public class StubChatModel implements ChatModel {

    static final String INVALID_OUTPUT = "Sorry, I cannot classify this complaint.";

    private final List<String> replies;
    private final List<Prompt> prompts = new ArrayList<>();

    public StubChatModel(String... replies) {
        this.replies = List.of(replies);
    }

    /** Synchronized because the {@code chaos} bean is shared by concurrent requests. */
    @Override
    public synchronized ChatResponse call(Prompt prompt) {
        prompts.add(prompt);
        String reply = replies.get(Math.min(prompts.size(), replies.size()) - 1);
        return new ChatResponse(List.of(new Generation(new AssistantMessage(reply))));
    }

    /** Prompts received so far, in order. */
    public synchronized List<Prompt> prompts() {
        return List.copyOf(prompts);
    }

    /** In the {@code chaos} profile the stub replaces the Ollama model and always returns invalid output. */
    @Configuration
    @Profile("chaos")
    static class Chaos {

        @Bean
        StubChatModel chaosChatModel() {
            return new StubChatModel(INVALID_OUTPUT);
        }
    }
}
