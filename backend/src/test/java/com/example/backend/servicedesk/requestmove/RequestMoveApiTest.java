package com.example.backend.servicedesk.requestmove;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.backend.ApiTest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class RequestMoveApiTest extends ApiTest {

    private static final AtomicInteger RUNS = new AtomicInteger();

    private RequestPostProcessor admin;
    private RequestPostProcessor agent;
    private RequestPostProcessor customer;
    private RequestPostProcessor stranger;
    private String from = "";
    private String to = "";
    private String fromType = "";
    private String toType = "";
    private String key = "";

    @BeforeEach
    void setUp() {
        int run = RUNS.incrementAndGet();
        admin = signedIn("move.admin@example.com", "管理者", "ADMIN");
        agent = signedIn("move" + run + ".agent@example.com", "担当者", "AGENT");
        customer = signedIn("move" + run + ".customer@example.com", "アリス", "CUSTOMER");
        stranger = signedIn("move" + run + ".stranger@example.com", "ボブ", "CUSTOMER");
        from = "MVA" + run;
        to = "MVB" + run;
        fromType = service(from, "移動元 " + run, "相談");
        toType = service(to, "移動先 " + run, "障害の報告");
        key = read(
                post(
                        "/api/services/" + from + "/requests",
                        Map.of("requestTypeId", fromType, "summary", "VPN がつながらない", "details", "", "answers", Map.of()),
                        customer),
                "$.key");
        assertThat(put(
                        "/api/requests/" + key + "/assignee",
                        Map.of("assigneeId", idOf("move" + run + ".agent@example.com")),
                        agent))
                .hasStatusOk();
        assertThat(transition(key, "IN_PROGRESS", agent)).hasStatusOk();
    }

    @Test
    void aMovedRequestStartsOverInTheDestinationUnderANewKey() {
        MvcTestResult moved = move(key, to, toType, agent);

        assertThat(moved).hasStatusOk();
        String newKey = read(moved, "$.key");
        assertThat(newKey).startsWith(to + "-");
        MvcTestResult request = get("/api/requests/" + newKey, agent);
        assertThat(request).bodyJson().extractingPath("$.itServiceKey").isEqualTo(to);
        assertThat(request).bodyJson().extractingPath("$.requestTypeName").isEqualTo("障害の報告");
        assertThat(request).bodyJson().extractingPath("$.workCategory").isEqualTo("INCIDENT");
        assertThat(request).bodyJson().extractingPath("$.status.category").isEqualTo("WAITING_FOR_SUPPORT");
        assertThat(request).bodyJson().extractingPath("$.assignee").isNull();
        assertThat(request).bodyJson().extractingPath("$.summary").isEqualTo("VPN がつながらない");
        assertThat(get("/api/requests/" + key, agent)).hasStatus(HttpStatus.NOT_FOUND);
        MvcTestResult history = get("/api/requests/" + newKey + "/activity", customer);
        assertThat(history).bodyJson().extractingPath("$[-1].change.type").isEqualTo("MOVED");
        assertThat(history).bodyJson().extractingPath("$[-1].change.from").isEqualTo(key);
        assertThat(history).bodyJson().extractingPath("$[-1].change.to").isEqualTo(newKey);
    }

    @Test
    void anyKeyOfARequestLeadsThoseWhoMaySeeItToItsCurrentKey() {
        String newKey = read(move(key, to, toType, agent), "$.key");

        assertThat(read(get("/api/request-keys/" + key, customer), "$.key")).isEqualTo(newKey);
        assertThat(read(get("/api/request-keys/" + key, agent), "$.key")).isEqualTo(newKey);
        assertThat(get("/api/request-keys/" + key, stranger)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(read(get("/api/request-keys/" + newKey, customer), "$.key")).isEqualTo(newKey);
        assertThat(get("/api/request-keys/" + newKey, stranger)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get("/api/request-keys/" + from + "-999999", customer)).hasStatus(HttpStatus.NOT_FOUND);

        handOnlyTo(to, List.of("move.admin@example.com"), admin);
        assertThat(get("/api/request-keys/" + key, agent)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void destinationsAreTheServicesTheReporterMayUse() {
        String closed = "MVC" + RUNS.incrementAndGet();
        service(closed, "契約のみ " + closed, "申請");
        openPortalOnlyTo(closed, List.of(), List.of(), admin);

        MvcTestResult destinations = get("/api/requests/" + key + "/destinations", agent);

        assertThat(destinations).hasStatusOk();
        List<String> keys = readAll(destinations, "$[*].key");
        assertThat(keys).contains(to).doesNotContain(from, closed);
        assertThat(readAll(destinations, "$[?(@.key == '" + to + "')].requestTypes[*].id"))
                .containsExactly(toType);
        assertThat(move(key, closed, typeOf(closed), agent)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void aRequestMovesOnlyToAnotherServiceAndOneOfItsTypes() {
        assertThat(move(key, from, fromType, agent)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(move(key, to, fromType, agent)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(move(key, to, UUID.randomUUID().toString(), agent)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get("/api/requests/" + key, agent)).hasStatusOk();
    }

    @Test
    void customersCannotMoveRequests() {
        assertThat(move(key, to, toType, customer)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/requests/" + key + "/destinations", customer)).hasStatus(HttpStatus.FORBIDDEN);
    }

    private String service(String itServiceKey, String name, String typeName) {
        assertThat(post("/api/services", Map.of("key", itServiceKey, "name", name, "description", ""), admin))
                .hasStatus(HttpStatus.CREATED);
        return read(
                post(
                        "/api/services/" + itServiceKey + "/request-types",
                        Map.of(
                                "name",
                                typeName,
                                "description",
                                "",
                                "workCategory",
                                typeName.equals("障害の報告") ? "INCIDENT" : "SERVICE_REQUEST",
                                "fields",
                                List.of()),
                        admin),
                "$.id");
    }

    private String typeOf(String itServiceKey) {
        return readAll(get("/api/services/" + itServiceKey + "/request-types", admin), "$[*].id")
                .getFirst();
    }

    private MvcTestResult move(String request, String itService, String type, RequestPostProcessor as) {
        return post("/api/requests/" + request + "/move", Map.of("itServiceKey", itService, "requestTypeId", type), as);
    }
}
