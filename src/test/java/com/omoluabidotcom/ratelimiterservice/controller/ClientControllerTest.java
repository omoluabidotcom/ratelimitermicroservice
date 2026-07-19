package com.omoluabidotcom.ratelimiterservice.controller;

import com.omoluabidotcom.ratelimiterservice.domain.Client;
import com.omoluabidotcom.ratelimiterservice.exception.ClientAlreadyExistsException;
import com.omoluabidotcom.ratelimiterservice.exception.ClientNotFoundException;
import com.omoluabidotcom.ratelimiterservice.exception.InvalidClientRequestException;
import com.omoluabidotcom.ratelimiterservice.service.ClientService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ClientController.class)
class ClientControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private ClientService clientService;

    @Test
    void createClientReturnsCreated() throws Exception {
        Client client = validClient("client-api-1");
        when(clientService.create(any(Client.class))).thenReturn(client);

        mockMvc.perform(post("/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(client)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientId").value("client-api-1"));
    }

    @Test
    void listClientsReturnsArray() throws Exception {
        when(clientService.findAll()).thenReturn(List.of(validClient("client-api-1")));

        mockMvc.perform(get("/clients"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].clientId").value("client-api-1"));
    }

    @Test
    void getClientByIdReturnsClient() throws Exception {
        when(clientService.findById("client-api-1")).thenReturn(validClient("client-api-1"));

        mockMvc.perform(get("/clients/client-api-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value("client-api-1"));
    }

    @Test
    void updateClientReturnsUpdatedRepresentation() throws Exception {
        Client client = validClient("client-api-1");
        client.setClientName("Updated");
        when(clientService.update(eq("client-api-1"), any(Client.class))).thenReturn(client);

        mockMvc.perform(put("/clients/client-api-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(client)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientName").value("Updated"));
    }

    @Test
    void deleteClientReturnsNoContent() throws Exception {
        doNothing().when(clientService).delete("client-api-1");

        mockMvc.perform(delete("/clients/client-api-1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void createClientDuplicateReturnsConflictResponse() throws Exception {
        Client client = validClient("client-api-1");
        when(clientService.create(any(Client.class))).thenThrow(new ClientAlreadyExistsException("client-api-1"));

        mockMvc.perform(post("/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(client)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Client already exists: client-api-1"))
                .andExpect(jsonPath("$.path").value("/clients"));
    }

    @Test
    void createClientValidationErrorReturnsBadRequestResponse() throws Exception {
        Client invalidClient = validClient("client-api-1");
        invalidClient.setClientName("");

        mockMvc.perform(post("/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidClient)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/clients"))
                .andExpect(jsonPath("$.validationErrors").isArray())
                .andExpect(jsonPath("$.validationErrors[0].field").exists());
    }

    @Test
    void getClientByIdNotFoundReturnsNotFoundResponse() throws Exception {
        when(clientService.findById("missing")).thenThrow(new ClientNotFoundException("missing"));

        mockMvc.perform(get("/clients/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Client not found: missing"))
                .andExpect(jsonPath("$.path").value("/clients/missing"));
    }

    @Test
    void updateClientNotFoundReturnsNotFoundResponse() throws Exception {
        Client client = validClient("missing");
        when(clientService.update(eq("missing"), any(Client.class))).thenThrow(new ClientNotFoundException("missing"));

        mockMvc.perform(put("/clients/missing")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(client)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Client not found: missing"));
    }

    @Test
    void updateClientIdMismatchReturnsBadRequestResponse() throws Exception {
        Client payload = validClient("client-b");
        when(clientService.update(eq("client-a"), any(Client.class)))
                .thenThrow(new InvalidClientRequestException("Path client id must match payload clientId"));

        mockMvc.perform(put("/clients/client-a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Path client id must match payload clientId"));
    }

    @Test
    void deleteClientNotFoundReturnsNotFoundResponse() throws Exception {
        doThrow(new ClientNotFoundException("missing")).when(clientService).delete("missing");

        mockMvc.perform(delete("/clients/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Client not found: missing"))
                .andExpect(jsonPath("$.path").value("/clients/missing"));
    }

    @Test
    void malformedJsonReturnsBadRequestResponse() throws Exception {
        mockMvc.perform(post("/clients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"a\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Malformed JSON request body"));
    }

    private static Client validClient(String clientId) {
        Client client = new Client();
        client.setClientId(clientId);
        client.setClientName("Client API 1");
        client.setRequestsPerMinute(60);
        client.setBurstCapacity(100);
        client.setEnabled(Boolean.TRUE);
        return client;
    }
}

