package cn.smartcourse;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "SMARTCOURSE_DEMO_TEST", matches = "true")
class DemoDatabaseTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    private String login(String username) throws Exception {
        var body = json.writeValueAsBytes(Map.of("username", username, "password", "SmartCourseDemo26!"));
        var response = mvc
            .perform(post("/api/auth/login").contentType("application/json").content(body))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse();
        return "Bearer " + json.readTree(response.getContentAsByteArray()).at("/data/token").asText();
    }

    @Test
    void studentReadsSeededSectionAndLogoutRevokesToken() throws Exception {
        String token = login("student_an");
        mvc.perform(
            get("/api/student/sections")
                .header("Authorization", token)
                .param("termId", "1")
                .param("keyword", "Java")
                .param("size", "1")
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(2))
            .andExpect(jsonPath("$.data.items[0].id").value("1"))
            .andExpect(jsonPath("$.data.items[0].remaining").value(23))
            .andExpect(jsonPath("$.data.items[0].meetings[0].weeks.length()").value(8));
        mvc.perform(
            get("/api/student/sections")
                .header("Authorization", token)
                .param("termId", "1")
                .param("page", "0")
        ).andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/logout").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(get("/api/terms").header("Authorization", token)).andExpect(status().isUnauthorized());
    }

    @Test
    void publicRequestsAndOtherRolesCannotReadStudentCatalog() throws Exception {
        mvc.perform(get("/api/terms")).andExpect(status().isUnauthorized());
        for (String username : new String[] { "teacher_lin", "admin_demo" }) {
            mvc.perform(
                get("/api/student/sections").param("termId", "1").header("Authorization", login(username))
            ).andExpect(status().isForbidden());
        }
    }
}
