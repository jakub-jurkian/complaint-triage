package com.complainttriage.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;

import com.complainttriage.ai.Category;
import com.complainttriage.ai.Language;
import com.complainttriage.ai.ReplyDrafter;
import com.complainttriage.ai.StubChatModel;
import com.complainttriage.ai.TriageResult;
import com.complainttriage.ai.Urgency;
import com.complainttriage.order.OrderFacts;
import com.complainttriage.rules.Decision;
import com.complainttriage.rules.ReplyTemplates;
import com.complainttriage.rules.Route;

class ReplyWriterTest {

    static final TriageResult TRIAGE =
            new TriageResult(Category.DELIVERY, Urgency.NORMAL, false, Language.EN, "Asks where the parcel is.");
    static final OrderFacts FACTS = new OrderFacts(BigDecimal.TEN, false, LocalDate.of(2018, 4, 3), -2, 0);
    static final Decision AUTOMATIC = new Decision(Route.AUTOMATIC_REPLY, Urgency.NORMAL, "Automatic reply.");
    static final Decision AGENT = new Decision(Route.AGENT, Urgency.NORMAL, "Agent.");

    static ReplyWriter writer(ChatModel model) {
        return new ReplyWriter(new ReplyTemplates(), new ReplyDrafter(ChatClient.builder(model)));
    }

    @Test
    void automaticReplyComesFromTheTemplateWithoutCallingTheModel() {
        var model = new StubChatModel("Model text.");

        var reply = writer(model).write("Where is my parcel?", TRIAGE, FACTS, AUTOMATIC);

        assertThat(reply).contains(new ReplyTemplates().automaticReply(Language.EN, FACTS.estimatedDeliveryDate()));
        assertThat(model.prompts()).isEmpty();
    }

    @Test
    void otherRoutesGetTheModelDraft() {
        var reply = writer(new StubChatModel("We are looking into it.")).write("Where is it?", TRIAGE, FACTS, AGENT);

        assertThat(reply).contains("We are looking into it.");
    }

    @Test
    void failedDraftGivesNoReply() {
        var unreachable = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                throw new IllegalStateException("Model unavailable");
            }
        };

        assertThat(writer(unreachable).write("Where is it?", TRIAGE, FACTS, AGENT)).isEmpty();
    }

    @Test
    void blankDraftGivesNoReply() {
        assertThat(writer(new StubChatModel("  ")).write("Where is it?", TRIAGE, FACTS, AGENT)).isEmpty();
    }
}
