package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.domain.Client;
import com.omoluabidotcom.ratelimiterservice.exception.ClientAlreadyExistsException;
import com.omoluabidotcom.ratelimiterservice.exception.ClientNotFoundException;
import com.omoluabidotcom.ratelimiterservice.exception.InvalidClientRequestException;
import com.omoluabidotcom.ratelimiterservice.repository.ClientRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClientServiceTest {

    private final ClientRepository clientRepository = Mockito.mock(ClientRepository.class);
    private final ClientConfigurationCache clientConfigurationCache = Mockito.mock(ClientConfigurationCache.class);
    private final ClientService clientService = new ClientService(clientRepository, clientConfigurationCache);

    @Test
    void createRejectsDuplicateClient() {
        Client client = validClient("client-dup");
        Mockito.when(clientRepository.existsById("client-dup")).thenReturn(true);

        assertThatThrownBy(() -> clientService.create(client))
                .isInstanceOf(ClientAlreadyExistsException.class)
                .hasMessageContaining("Client already exists");
    }

    @Test
    void createUpdatesClientConfigurationCache() {
        Client client = validClient("client-create");
        Mockito.when(clientRepository.existsById("client-create")).thenReturn(false);
        Mockito.when(clientRepository.save(client)).thenReturn(client);

        Client result = clientService.create(client);

        assertThat(result).isSameAs(client);
        Mockito.verify(clientConfigurationCache).put(client);
    }

    @Test
    void findByIdThrowsWhenClientDoesNotExist() {
        Mockito.when(clientRepository.findById("missing-client")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> clientService.findById("missing-client"))
                .isInstanceOf(ClientNotFoundException.class)
                .hasMessageContaining("Client not found");
    }

    @Test
    void updateCopiesMutableFields() {
        Client existing = validClient("client-update");
        Client updated = validClient("client-update");
        updated.setClientName("Updated Name");
        updated.setRequestsPerMinute(120);
        updated.setBurstCapacity(240);
        updated.setEnabled(Boolean.FALSE);

        Mockito.when(clientRepository.findById("client-update")).thenReturn(Optional.of(existing));
        Mockito.when(clientRepository.save(Mockito.any(Client.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Client result = clientService.update("client-update", updated);

        assertThat(result.getClientName()).isEqualTo("Updated Name");
        assertThat(result.getRequestsPerMinute()).isEqualTo(120);
        assertThat(result.getBurstCapacity()).isEqualTo(240);
        assertThat(result.getEnabled()).isFalse();
        Mockito.verify(clientConfigurationCache).put(result);
    }

    @Test
    void findAllReturnsRepositoryResults() {
        Mockito.when(clientRepository.findAll()).thenReturn(List.of(validClient("client-1")));

        assertThat(clientService.findAll()).hasSize(1);
    }

    @Test
    void updateRejectsMismatchedPathAndPayloadIds() {
        Client updated = validClient("client-a");

        assertThatThrownBy(() -> clientService.update("client-b", updated))
                .isInstanceOf(InvalidClientRequestException.class)
                .hasMessageContaining("must match");
    }

    @Test
    void deleteThrowsWhenClientDoesNotExist() {
        Mockito.when(clientRepository.existsById("missing-client")).thenReturn(false);

        assertThatThrownBy(() -> clientService.delete("missing-client"))
                .isInstanceOf(ClientNotFoundException.class)
                .hasMessageContaining("Client not found");
    }

    @Test
    void deleteEvictsClientFromConfigurationCache() {
        Mockito.when(clientRepository.existsById("client-delete")).thenReturn(true);

        clientService.delete("client-delete");

        Mockito.verify(clientRepository).deleteById("client-delete");
        Mockito.verify(clientConfigurationCache).evict("client-delete");
    }

    private static Client validClient(String clientId) {
        Client client = new Client();
        client.setClientId(clientId);
        client.setClientName("Client");
        client.setRequestsPerMinute(60);
        client.setBurstCapacity(100);
        client.setEnabled(Boolean.TRUE);
        return client;
    }
}

