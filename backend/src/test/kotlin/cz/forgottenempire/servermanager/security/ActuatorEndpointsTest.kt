package cz.forgottenempire.servermanager.security

import cz.forgottenempire.servermanager.support.AbstractIntegrationTest
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.Test
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

class ActuatorEndpointsTest : AbstractIntegrationTest() {

    @Test
    fun `health is public and reports only the overall status`() {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("UP"))
            .andExpect(jsonPath("$.components").doesNotExist())
    }

    @Test
    fun `other actuator endpoints are not exposed`() {
        // Unmatched paths fall through to the SPA resource handler, so check that no actuator data comes back
        mockMvc.perform(get("/actuator/env"))
            .andExpect(content().string(not(containsString("propertySources"))))
    }
}
