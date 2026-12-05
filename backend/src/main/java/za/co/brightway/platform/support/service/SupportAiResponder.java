package za.co.brightway.platform.support.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import za.co.brightway.platform.shared.account.AccountDirectory;
import za.co.brightway.platform.support.ai.AiSupportPort;
import za.co.brightway.platform.support.domain.SupportMessage;
import za.co.brightway.platform.support.domain.SupportRequest;
import za.co.brightway.platform.support.repo.SupportMessageRepository;
import za.co.brightway.platform.support.repo.SupportRequestRepository;

/**
 * Lets the AI assistant answer a customer's message in the background. It stays out of the way once a person
 * has replied, and says nothing when the model decides the question needs a person. The request stays OPEN either
 * way, so it remains in the team's queue.
 */
@Component
class SupportAiResponder {

    private static final Logger log = LoggerFactory.getLogger(SupportAiResponder.class);
    private static final int MAX_TURNS = 12;
    private static final int MAX_AI_REPLIES = 5;

    private final AiSupportPort ai;
    private final SupportRequestRepository requests;
    private final SupportMessageRepository messages;
    private final AccountDirectory accounts;
    private final SupportNotifications notifications;
    private final JdbcTemplate jdbc;
    private final ExecutorService executor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "support-ai");
        t.setDaemon(true);
        return t;
    });

    SupportAiResponder(AiSupportPort ai, SupportRequestRepository requests, SupportMessageRepository messages,
                       AccountDirectory accounts, SupportNotifications notifications, JdbcTemplate jdbc) {
        this.ai = ai;
        this.requests = requests;
        this.messages = messages;
        this.accounts = accounts;
        this.notifications = notifications;
        this.jdbc = jdbc;
    }

    /** Call after the customer's message is committed. */
    void respondLater(UUID requestId) {
        if (!ai.enabled()) {
            return;
        }
        executor.submit(() -> {
            try {
                respond(requestId);
            } catch (RuntimeException e) {
                log.warn("AI support reply skipped: {}", e.getMessage());
            }
        });
    }

    private void respond(UUID requestId) {
        SupportRequest request = requests.findById(requestId).orElse(null);
        if (request == null || request.getAssignedTo() != null || SupportRequest.RESOLVED.equals(request.getStatus())) {
            return;
        }
        List<SupportMessage> all = messages.findByRequestIdOrderByCreatedAtAsc(requestId);
        if (all.isEmpty() || all.get(all.size() - 1).isFromStaff()) {
            return; // nothing new from the customer
        }
        if (all.stream().filter(SupportMessage::isAi).count() >= MAX_AI_REPLIES) {
            return;
        }
        List<SupportMessage> recent = all.subList(Math.max(0, all.size() - MAX_TURNS), all.size());
        List<AiSupportPort.Turn> turns = new ArrayList<>();
        for (SupportMessage m : recent) {
            turns.add(new AiSupportPort.Turn(m.isFromStaff(), m.getBody()));
        }
        List<AiSupportPort.Article> articles = jdbc.query(
                "SELECT question, answer FROM faq_items WHERE active = TRUE ORDER BY sort_order, question",
                (rs, i) -> new AiSupportPort.Article(rs.getString("question"), rs.getString("answer")));
        String reply = ai.answer(request.getSubject(), turns, articles)
                .map(r -> SupportService.multiLine(r, SupportService.MAX_MESSAGE))
                .orElse("");
        if (reply.length() < 2) {
            return;
        }
        messages.save(SupportMessage.fromAi(requestId, reply));
        accounts.emailOf(request.getUserId()).ifPresent(to -> notifications.toCustomer(to, request.getSubject(), reply));
    }
}
