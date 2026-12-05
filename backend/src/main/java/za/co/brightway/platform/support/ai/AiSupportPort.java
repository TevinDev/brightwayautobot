package za.co.brightway.platform.support.ai;

import java.util.List;
import java.util.Optional;

/**
 * Port for the model that answers customer support messages. Adapters return UNTRUSTED text:
 * the caller trims it and limits its length before saving.
 */
public interface AiSupportPort {

    /** One earlier message in the conversation. */
    record Turn(boolean fromBrightway, String text) {
    }

    /** A help article the model may rely on. */
    record Article(String question, String answer) {
    }

    /** True when a real provider is configured. */
    boolean enabled();

    /**
     * @param history the conversation so far, oldest first, ending with the customer's newest message
     * @return the answer, or empty when the question needs a person (the model could not answer from the articles)
     * @throws AiUnavailableException on timeouts, quota errors or unusable responses
     */
    Optional<String> answer(String subject, List<Turn> history, List<Article> articles);

    class AiUnavailableException extends RuntimeException {
        public AiUnavailableException(String message) {
            super(message);
        }

        public AiUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
