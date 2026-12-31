package dev.bapp;

import dev.bapp.TabletView.Reply;
import java.util.List;

/** Intentions only. Each loader validates and executes them on the server. */
public final class TabletRequests {
    private TabletRequests() {}

    public enum Order {
        RECENT,
        BOND,
        TIME,
        MET
    }

    public enum Display {
        HIDDEN,
        SHORT,
        FULL
    }

    public record Query(
            String text,
            List<Integer> roles,
            int order,
            boolean carried,
            boolean sent,
            int page,
            int request) {}

    public record Management(String action, String serial, String ticket, int request) {}

    public record Waiting(Management sent, long started) {
        public boolean expired(long now) {
            return now - started >= 10_000;
        }

        public boolean accepts(Management response) {
            if (sent.request == 0
                    || response.request != sent.request
                    || !sent.serial.equals(response.serial)) {
                return false;
            }
            return switch (sent.action) {
                case "prepare" ->
                        response.action.equals("ticket") || response.action.equals("failed");
                case "erase" ->
                        response.action.equals("erased") || response.action.equals("failed");
                case "confirm" ->
                        response.action.equals("released") || response.action.equals("failed");
                case "adopt" ->
                        response.action.equals("adopted") || response.action.equals("adopt_failed");
                default -> false;
            };
        }
    }

    public record Mail(
            String action, String ticket, String target, String message, int color, int request) {
        public boolean expects(Reply type, int sequence) {
            if (request == 0 || sequence != request) {
                return false;
            }
            return switch (action) {
                case "mail", "letters", "sentLetters" -> type == Reply.MAIL;
                case "refresh" -> type == Reply.REFRESH;
                case "send", "claim", "decline" -> type == Reply.DONE || type == Reply.FAILED;
                default -> false;
            };
        }
    }
}
