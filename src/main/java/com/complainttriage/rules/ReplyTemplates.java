package com.complainttriage.rules;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.complainttriage.ai.Language;

/**
 * Fixed replies for the automatic-reply route, filled with the estimated delivery date.
 * No model-written text is used, so a message cannot make the reply promise anything.
 */
@Component
public class ReplyTemplates {

    private static final DateTimeFormatter POLISH_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter PORTUGUESE_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter ENGLISH_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    /** @param language the language of the message; English when it is unknown */
    public String automaticReply(Language language, LocalDate estimatedDeliveryDate) {
        if (language == Language.PL) {
            return "Dzień dobry, dziękujemy za wiadomość. Zamówienie jest w drodze, a przewidywany termin doręczenia to "
                    + POLISH_DATE.format(estimatedDeliveryDate)
                    + ". Jeśli do tego dnia przesyłka nie dotrze, prosimy o ponowny kontakt.";
        }
        if (language == Language.PT) {
            return "Olá, obrigado pela sua mensagem. Seu pedido está a caminho e a previsão de entrega é "
                    + PORTUGUESE_DATE.format(estimatedDeliveryDate)
                    + ". Se ele não chegar até essa data, entre em contato conosco novamente.";
        }
        return "Hello, thank you for your message. Your order is on its way and is expected to arrive by "
                + ENGLISH_DATE.format(estimatedDeliveryDate)
                + ". If it has not arrived by then, please write to us again.";
    }
}
