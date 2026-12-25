package com.aiguidedpractice.backend.tutor.service;

import com.aiguidedpractice.backend.learning.domain.Question;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HttpTutorClientTest {
    @Test
    void keepsSolverMetadataSeparateFromStudentDeltas() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                byte[] body = """
                        {"type":"delta","text":"Try multiplying first."}
                        {"type":"done","usedSolver":true,"model":"gemini","inputTokens":234,"outputTokens":31}
                        """.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        try {
            var endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
            var client = new HttpTutorClient(new ObjectMapper(), new LocalTutorClient(), endpoint, "test");
            var question = new Question("q", null, "2+3*4", List.of(), "14", null, null);
            var student = new StringBuilder();
            var usage = new java.util.ArrayList<TutorClient.Usage>();
            var reply = client.stream(question, "Help", 1, true,
                    new TutorClient.Context("20", List.of(), 1000, usage::add), student::append);
            assertEquals(List.of(new TutorClient.Usage("gemini", 234, 31)), usage);
            assertEquals(new TutorClient.Reply("Try multiplying first.", true), reply);
            assertEquals(reply.text(), student.toString());
        } finally {
            server.stop(0);
        }
    }
}
