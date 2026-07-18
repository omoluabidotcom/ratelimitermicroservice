package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.domain.Client;
import com.omoluabidotcom.ratelimiterservice.exception.ClientAlreadyExistsException;
import com.omoluabidotcom.ratelimiterservice.exception.ClientNotFoundException;
import com.omoluabidotcom.ratelimiterservice.exception.InvalidClientRequestException;
import com.omoluabidotcom.ratelimiterservice.repository.ClientRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class ClientService {

    private final ClientRepository clientRepository;

    public ClientService(ClientRepository clientRepository) {
        this.clientRepository = clientRepository;
    }

    public Client create(Client client) {
        if (clientRepository.existsById(client.getClientId())) {
            throw new ClientAlreadyExistsException(client.getClientId());
        }
        return clientRepository.save(client);
    }

    @Transactional(readOnly = true)
    public List<Client> findAll() {
        return clientRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Client findById(String clientId) {
        return clientRepository.findById(clientId)
                .orElseThrow(() -> new ClientNotFoundException(clientId));
    }

    public Client update(String clientId, Client updatedClient) {
        if (!clientId.equals(updatedClient.getClientId())) {
            throw new InvalidClientRequestException("Path client id must match payload clientId");
        }

        Client existing = findById(clientId);
        existing.setClientName(updatedClient.getClientName());
        existing.setRequestsPerMinute(updatedClient.getRequestsPerMinute());
        existing.setBurstCapacity(updatedClient.getBurstCapacity());
        existing.setEnabled(updatedClient.getEnabled());
        return clientRepository.save(existing);
    }

    public void delete(String clientId) {
        if (!clientRepository.existsById(clientId)) {
            throw new ClientNotFoundException(clientId);
        }
        clientRepository.deleteById(clientId);
    }
}

