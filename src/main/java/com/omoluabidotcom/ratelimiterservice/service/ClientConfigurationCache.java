package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.domain.Client;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

@Component
public class ClientConfigurationCache {

    private final Map<String, Client> clientCache = new ConcurrentHashMap<>();

    public Client get(String clientId, Function<String, Client> loader) {
        return clientCache.computeIfAbsent(clientId, loader);
    }

    public void put(Client client) {
        clientCache.put(client.getClientId(), client);
    }

    public void evict(String clientId) {
        clientCache.remove(clientId);
    }
}

