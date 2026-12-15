package com.tivnox.server.realtime;

import java.util.LinkedHashMap;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tivnox.server.command.CommandResolved;
import com.tivnox.server.session.SessionChanged;

@Component
public class ConsoleEvents {

    private final ConsoleHub consoles;
    private final PresenceSweeper presence;
    private final ObjectMapper json;

    public ConsoleEvents(ConsoleHub consoles, PresenceSweeper presence, ObjectMapper json) {
        this.consoles = consoles;
        this.presence = presence;
        this.json = json;
    }

    @EventListener
    public void onSession(SessionChanged event) {
        presence.publishView(event.tenantId(), event.stationId());
    }

    @EventListener
    public void onCommand(CommandResolved event) {
        LinkedHashMap<String, Object> body = new LinkedHashMap<>();
        body.put("v", 1);
        body.put("type", "command.result");
        body.put("command_id", event.commandId());
        body.put("result", event.result());
        if (event.reason() != null) {
            body.put("reason", event.reason());
        }
        try {
            consoles.publish(event.tenantId(), json.writeValueAsString(body));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
        presence.publishView(event.tenantId(), event.stationId());
    }
}
