package com.tivnox.server.realtime.api;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

@Configuration
@EnableWebSocket
@ConditionalOnProperty(prefix = "tivnox.realtime", name = "websocket", havingValue = "true", matchIfMissing = true)
public class RealtimeSockets implements WebSocketConfigurer {

    private final DeviceSocketHandler devices;
    private final ConsoleSocketHandler consoles;

    public RealtimeSockets(DeviceSocketHandler devices, ConsoleSocketHandler consoles) {
        this.devices = devices;
        this.consoles = consoles;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(devices, "/ws/device").addInterceptors(devices).setAllowedOriginPatterns("*");
        registry.addHandler(consoles, "/ws/console").addInterceptors(consoles).setAllowedOriginPatterns("*");
    }

    @Bean
    ServletServerContainerFactoryBean websocketContainer() {
        ServletServerContainerFactoryBean container = new ServletServerContainerFactoryBean();
        container.setMaxTextMessageBufferSize(DeviceSocketHandler.MAX_FRAME);
        container.setMaxBinaryMessageBufferSize(DeviceSocketHandler.MAX_FRAME);
        return container;
    }
}
