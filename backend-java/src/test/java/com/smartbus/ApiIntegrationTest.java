package com.smartbus;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * End-to-end REST test with the real Spring Security rules, JSON mapping and validation (in-memory H2 database).
 * Run with:  mvn test
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiIntegrationTest {
    @Autowired
    MockMvc mvc;

    private String login(String user, String pass) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + user + "\",\"password\":\"" + pass + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.access_token");
    }

    private ResultActions asAdmin(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder b, String json) throws Exception {
        return mvc.perform(b.header("Authorization", "Bearer " + login("admin", "admin123")).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private void registerBus(String id, String number) throws Exception {
        asAdmin(post("/api/v1/buses"), "{\"bus_id\":\"" + id + "\",\"bus_number\":\"" + number + "\",\"capacity\":50}").andExpect(status().isCreated());
    }

    @Test
    void healthIsPublicAndSampleDataExists() throws Exception {
        mvc.perform(get("/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("healthy"));
        String token = login("admin", "admin123");
        mvc.perform(get("/api/v1/routes").header("Authorization", "Bearer " + token)).andExpect(status().isOk()).andExpect(jsonPath("$[0].route_id").exists());
    }

    @Test
    void dashboardEndpointsNeedALogin() throws Exception {
        mvc.perform(get("/api/v1/buses")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/activity")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/buses").header("Authorization", "Bearer not-a-token")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aViewerCanReadButCannotChangeAnything() throws Exception {
        String viewer = login("viewer", "viewer123");
        mvc.perform(get("/api/v1/buses").header("Authorization", "Bearer " + viewer)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/buses").header("Authorization", "Bearer " + viewer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"bus_id\":\"V1\",\"bus_number\":\"V-1\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/buses/BUS001/passenger-events").header("Authorization", "Bearer " + viewer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"event_id\":\"x\",\"type\":\"ENTRY\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/buses/BUS001/gps").header("Authorization", "Bearer " + viewer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lat\":12.9,\"lon\":77.6}")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/buses/BUS001").header("Authorization", "Bearer " + viewer)).andExpect(status().isForbidden());
    }

    @Test
    void passengersCannotReachAnyAdminOrWriteEndpoint() throws Exception {
        mvc.perform(post("/api/v1/buses/BUS001/passenger-events").contentType(MediaType.APPLICATION_JSON).content("{\"event_id\":\"x\",\"type\":\"ENTRY\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/buses/BUS001/gps").contentType(MediaType.APPLICATION_JSON).content("{\"lat\":12.9,\"lon\":77.6}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/buses/BUS001/count-adjustments").contentType(MediaType.APPLICATION_JSON).content("{\"passengers\":0}")).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/v1/buses/BUS001").contentType(MediaType.APPLICATION_JSON).content("{\"capacity\":10}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/public/buses")).andExpect(status().isOk());
    }

    @Test
    void countingEnforcesTheRulesAndFeedsThePassengerPage() throws Exception {
        registerBus("IT1", "KA-IT-0001");
        asAdmin(post("/api/v1/buses/IT1/passenger-events"), "{\"event_id\":\"a1\",\"type\":\"ENTRY\",\"track_id\":3,\"confidence\":0.9}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.bus.occupancy.passengers").value(1)).andExpect(jsonPath("$.bus.occupancy.available_seats").value(49));
        asAdmin(post("/api/v1/buses/IT1/passenger-events"), "{\"event_id\":\"a1\",\"type\":\"ENTRY\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.accepted").value(false)).andExpect(jsonPath("$.duplicate").value(true));
        asAdmin(post("/api/v1/buses/IT1/passenger-events"), "{\"event_id\":\"a2\",\"type\":\"EXIT\"}").andExpect(jsonPath("$.bus.occupancy.passengers").value(0));
        asAdmin(post("/api/v1/buses/IT1/passenger-events"), "{\"event_id\":\"a3\",\"type\":\"EXIT\"}")
                .andExpect(jsonPath("$.accepted").value(false)).andExpect(jsonPath("$.reason").value("BUS_EMPTY"));
        asAdmin(post("/api/v1/buses/IT1/passenger-events"), "{\"event_id\":\"a4\",\"type\":\"TELEPORT\"}").andExpect(status().isUnprocessableEntity());
        asAdmin(post("/api/v1/buses/IT1/count-adjustments"), "{\"passengers\":99}").andExpect(status().isUnprocessableEntity());
        asAdmin(post("/api/v1/buses/IT1/count-adjustments"), "{\"passengers\":38,\"reason\":\"test\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.occupancy.status").value("full"));

        String pub = mvc.perform(get("/api/v1/public/buses?q=IT-0001")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].passengers").value(38)).andExpect(jsonPath("$[0].capacity").value(50))
                .andExpect(jsonPath("$[0].available_seats").value(12)).andExpect(jsonPath("$[0].status_label").value("Full"))
                .andReturn().getResponse().getContentAsString();
        assertFalse(pub.contains("device"));
        assertFalse(pub.contains("camera"));
        mvc.perform(get("/api/v1/public/occupancy-config")).andExpect(jsonPath("$.categories[1].min").value(13)).andExpect(jsonPath("$.categories[2].max").value(37));
    }

    @Test
    void gpsFlowWithSimulatedLabelRouteHistoryAndDeviceKey() throws Exception {
        registerBus("IT2", "KA-IT-0002");
        asAdmin(post("/api/v1/buses/IT2/gps"), "{\"lat\":12.9,\"lon\":77.6,\"accuracy\":8,\"speed_mps\":10,\"simulated\":true}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.location.simulated").value(true))
                .andExpect(jsonPath("$.location.source").value("SIMULATED")).andExpect(jsonPath("$.location.speed_kmh").value(36.0));
        asAdmin(post("/api/v1/buses/IT2/gps"), "{\"lat\":123,\"lon\":77.6}").andExpect(status().isUnprocessableEntity());
        asAdmin(get("/api/v1/buses/IT2/route-history"), "").andExpect(status().isOk()).andExpect(jsonPath("$[0].simulated").value(true));

        String body = asAdmin(post("/api/v1/buses/IT2/device-key"), "").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String key = JsonPath.read(body, "$.device_key");
        mvc.perform(post("/api/v1/device/gps").header("X-Device-Key", key).contentType(MediaType.APPLICATION_JSON).content("{\"lat\":12.95,\"lon\":77.61,\"accuracy\":5}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.bus_id").value("IT2")).andExpect(jsonPath("$.location.source").value("DEVICE"))
                .andExpect(jsonPath("$.location.simulated").value(false));
        mvc.perform(get("/api/v1/device/gps?lat=12.96&lon=77.62&acc=6&speed=5&key=" + key)).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/device/gps").header("X-Device-Key", "wrong").contentType(MediaType.APPLICATION_JSON).content("{\"lat\":12.95,\"lon\":77.61}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/device/gps").contentType(MediaType.APPLICATION_JSON).content("{\"lat\":12.95,\"lon\":77.61}")).andExpect(status().isUnauthorized());
        // a device key can NOT be used on the dashboard endpoints
        mvc.perform(get("/api/v1/buses").header("X-Device-Key", key)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/buses/IT2/passenger-events").header("X-Device-Key", key).contentType(MediaType.APPLICATION_JSON)
                .content("{\"event_id\":\"d1\",\"type\":\"ENTRY\"}")).andExpect(status().isForbidden());
    }

    @Test
    void cameraStatusAndActivityFilters() throws Exception {
        registerBus("IT3", "KA-IT-0003");
        asAdmin(post("/api/v1/buses/IT3/camera-status"), "{\"state\":\"RUNNING\",\"fps\":11.5,\"avg_confidence\":0.8,\"people_visible\":2}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.health").value("active"));
        asAdmin(post("/api/v1/buses/IT3/camera-status"), "{\"state\":\"EXPLODED\"}").andExpect(status().isUnprocessableEntity());
        asAdmin(post("/api/v1/buses/IT3/passenger-events"), "{\"event_id\":\"c1\",\"type\":\"ENTRY\",\"track_id\":9,\"confidence\":0.7}").andExpect(status().isCreated());
        String log = asAdmin(get("/api/v1/activity?bus_id=IT3&type=ENTRY"), "").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(log.contains("Person #9"));
        assertFalse(log.contains("CAMERA_STARTED"));
        asAdmin(get("/api/v1/activity?bus_id=IT3&from=2999-01-01T00:00:00Z"), "").andExpect(jsonPath("$").isEmpty());
        asAdmin(get("/api/v1/activity?from=not-a-date"), "").andExpect(status().isUnprocessableEntity());
    }
}
