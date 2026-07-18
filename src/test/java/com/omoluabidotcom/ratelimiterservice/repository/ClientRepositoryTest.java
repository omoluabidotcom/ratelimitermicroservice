package com.omoluabidotcom.ratelimiterservice.repository;

import com.omoluabidotcom.ratelimiterservice.domain.Client;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class ClientRepositoryTest {

    @Autowired
    private ClientRepository clientRepository;

    @Test
    void saveAndFindClient() {
        Client client = clientRepository.save(validClient("client-repo-1"));

        Client loaded = clientRepository.findById(client.getClientId()).orElseThrow();

        assertThat(loaded.getClientName()).isEqualTo("Client Repo 1");
        assertThat(loaded.getRequestsPerMinute()).isEqualTo(60);
        assertThat(loaded.getBurstCapacity()).isEqualTo(100);
        assertThat(loaded.getEnabled()).isTrue();
        assertThat(loaded.getCreatedDate()).isNotNull();
        assertThat(loaded.getUpdatedDate()).isNotNull();
    }

    private static Client validClient(String clientId) {
        Client client = new Client();
        client.setClientId(clientId);
        client.setClientName("Client Repo 1");
        client.setRequestsPerMinute(60);
        client.setBurstCapacity(100);
        client.setEnabled(Boolean.TRUE);
        return client;
    }
}

