package cz.forgottenempire.servermanager.additionalserver

import com.jayway.jsonpath.JsonPath
import cz.forgottenempire.servermanager.security.permission.PermissionCode
import cz.forgottenempire.servermanager.support.AbstractIntegrationTest
import cz.forgottenempire.servermanager.support.dsl.Builders
import org.awaitility.Awaitility.await
import org.hamcrest.Matchers.hasItem
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration

private val TEST_ROOT: Path = Path.of(System.getProperty("java.io.tmpdir"), "arma-server-manager-test")
private val BASE_DIR: Path = TEST_ROOT.resolve("additional-server-bin")

@TestPropertySource(
    properties = [
        "additional-servers.executable-base-path=" +
            "\${java.io.tmpdir}/arma-server-manager-test/additional-server-bin",
    ],
)
class AdditionalServerJourneyTest : AbstractIntegrationTest() {

    @Autowired
    private lateinit var repository: AdditionalServerRepository

    @Autowired
    private lateinit var statusQueryJob: AdditionalServerStatusQueryJob

    private val path = "/api/additionalServers"
    private lateinit var executable: Path
    private lateinit var workingDirectory: Path

    @BeforeEach
    fun createExecutable() {
        Files.createDirectories(BASE_DIR)
        executable = BASE_DIR.resolve("server.sh")
        Files.writeString(executable, "#!/bin/sh\n")
        executable.toFile().setExecutable(true)
        workingDirectory = Files.createDirectories(TEST_ROOT.resolve("additional-server-workdir"))
    }

    @AfterEach
    fun removeServers() {
        repository.findAll().forEach { server ->
            api().post("$path/${server.id}/stop")
            await().atMost(Duration.ofSeconds(5)).until { isOff(server.id) }
        }
        repository.deleteAll()
    }

    @Test
    fun `server is created, updated, started, stopped and deleted`() {
        val id = createServer("Minecraft", """["-jar", "server.jar"]""")

        api().get(path)
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.launchSettingsEditable").value(true))
            .andExpect(jsonPath("$.servers[0].name").value("Minecraft"))
            .andExpect(jsonPath("$.servers[0].arguments[1]").value("server.jar"))

        api().put("$path/$id", requestJson("Minecraft SMP", """["nogui"]"""))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.name").value("Minecraft SMP"))
            .andExpect(jsonPath("$.arguments.length()").value(1))
            .andExpect(jsonPath("$.arguments[0]").value("nogui"))

        api().post("$path/$id/start").andExpect(status().isOk)
        api().get("$path/$id").andExpect(jsonPath("$.status").value("RUNNING"))
        api().delete("$path/$id").andExpect(status().isConflict)

        api().post("$path/$id/stop").andExpect(status().isOk)
        await().atMost(Duration.ofSeconds(5)).until { isOff(id) }

        api().delete("$path/$id").andExpect(status().isNoContent)
        api().get("$path/$id").andExpect(status().isNotFound)
    }

    @Test
    fun `server can't start while another additional server uses one of its ports`() {
        val gmod = createServer("Garry's Mod", "[]", ports = "[27015]")
        val css = createServer("Counter-Strike: Source", "[]", ports = "[27020, 27015]")

        api().post("$path/$gmod/start").andExpect(status().isOk)
        api().post("$path/$css/start")
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value("Port conflict: Server 'Garry's Mod' already uses port 27015."))
    }

    @Test
    fun `queried server starts as starting and its query port counts as used`() {
        val gmod = createServer("Garry's Mod", "[]", queryType = "A2S", queryPort = 27016)
        val css = createServer("Counter-Strike: Source", "[]", ports = "[27016]")

        api().post("$path/$gmod/start").andExpect(status().isOk)
        api().get("$path/$gmod").andExpect(jsonPath("$.status").value("STARTING"))
        api().post("$path/$css/start")
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value("Port conflict: Server 'Garry's Mod' already uses port 27016."))
    }

    @Test
    fun `server queried by a status script becomes running with its player counts`() {
        val scripts = Files.createDirectories(BASE_DIR.resolve(StatusScripts.DIRECTORY_NAME))
        val script = Files.writeString(
            scripts.resolve("journey-status.sh"),
            "#!/bin/sh\necho '{\"playersOnline\": 2, \"maxPlayers\": 10}'\n",
        )
        script.toFile().setExecutable(true)

        api().get("$path/status-scripts")
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.scripts").value(hasItem("journey-status.sh")))
        val id = createServer(
            "Minecraft",
            "[]",
            queryType = "SCRIPT",
            queryPort = 25565,
            queryScript = "journey-status.sh",
        )
        api().get("$path/$id").andExpect(jsonPath("$.queryScript").value("journey-status.sh"))

        api().post("$path/$id/start").andExpect(status().isOk)
        statusQueryJob.queryServers()

        api().get("$path/$id")
            .andExpect(jsonPath("$.status").value("RUNNING"))
            .andExpect(jsonPath("$.playersOnline").value(2))
            .andExpect(jsonPath("$.maxPlayers").value(10))
    }

    @Test
    fun `server queried by an unknown or missing status script is rejected`() {
        api().postJson(path, requestJson("No script", "[]", queryType = "SCRIPT", queryPort = 25565))
            .andExpect(status().isBadRequest)
        api().postJson(
            path,
            requestJson("Unknown", "[]", queryType = "SCRIPT", queryPort = 25565, queryScript = "missing.sh"),
        ).andExpect(status().isBadRequest)
        api().postJson(
            path,
            requestJson("Escape", "[]", queryType = "SCRIPT", queryPort = 25565, queryScript = "../server.sh"),
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `user without manage permission can't list status scripts`() {
        mockMvc.perform(
            MockMvcRequestBuilders.get("$path/status-scripts")
                .with(user("viewer").authorities(SimpleGrantedAuthority(PermissionCode.ADDITIONAL_SERVER_VIEW))),
        ).andExpect(status().isForbidden)
    }

    @Test
    fun `queried server without query port is rejected`() {
        api().postJson(path, requestJson("No port", "[]", queryType = "A2S")).andExpect(status().isBadRequest)
    }

    @Test
    fun `port conflicts between native and additional servers are refused in both directions`() {
        val nativeId = createNativeServer(port = 2402)
        val additional = createServer("Side server", "[]", ports = "[2403]")

        api().post("/api/server/$nativeId/start").andExpect(status().isOk)
        api().post("$path/$additional/start")
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value("Port conflict: Server 'Native server' already uses port 2403."))

        stopNativeServer(nativeId)
        api().post("$path/$additional/start").andExpect(status().isOk)
        api().post("/api/server/$nativeId/start")
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value("Port conflict: Server 'Side server' already uses port 2403."))

        api().delete("/api/server/$nativeId").andExpect(status().isNoContent)
    }

    @Test
    fun `duplicate and out-of-range ports are rejected`() {
        api().postJson(path, requestJson("Dupes", "[]", ports = "[27015, 27015]")).andExpect(status().isBadRequest)
        api().postJson(path, requestJson("Range", "[]", ports = "[70000]")).andExpect(status().isBadRequest)
    }

    @Test
    fun `executable outside base path is rejected`() {
        val outside = TEST_ROOT.resolve("outside.sh")
        Files.writeString(outside, "#!/bin/sh\n")
        outside.toFile().setExecutable(true)

        api().postJson(path, requestJson("Outside", "[]", outside))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("must be located in")))
    }

    @Test
    fun `blank name is rejected`() {
        api().postJson(path, requestJson("", "[]")).andExpect(status().isBadRequest)
    }

    @Test
    fun `log tail and download return the server log`() {
        val id = createServer("Valheim", "[]")
        val logFile = TEST_ROOT.resolve("logs/additional-server-$id/log.txt")
        Files.createDirectories(logFile.parent)
        Files.writeString(logFile, "first line\nsecond line\n")

        api().get("$path/$id/log?count=1")
            .andExpect(status().isOk)
            .andExpect(content().string(org.hamcrest.Matchers.containsString("second line")))
        api().get("$path/$id/log/download")
            .andExpect(status().isOk)
            .andExpect(content().string("first line\nsecond line\n"))
    }

    @Test
    fun `user without manage permission can't create servers`() {
        mockMvc.perform(
            MockMvcRequestBuilders.post(path)
                .with(csrf())
                .with(
                    user("operator").authorities(
                        SimpleGrantedAuthority(PermissionCode.ADDITIONAL_SERVER_VIEW),
                        SimpleGrantedAuthority(PermissionCode.ADDITIONAL_SERVER_OPERATE),
                    ),
                )
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestJson("Sneaky", "[]")),
        ).andExpect(status().isForbidden)
    }

    @Test
    fun `user without logs permission can't read logs`() {
        val id = createServer("Terraria", "[]")

        mockMvc.perform(
            MockMvcRequestBuilders.get("$path/$id/log")
                .with(user("viewer").authorities(SimpleGrantedAuthority(PermissionCode.ADDITIONAL_SERVER_VIEW))),
        ).andExpect(status().isForbidden)
    }

    private fun createNativeServer(port: Int): Long {
        val response = api().post("/api/server", Builders.arma3Server("Native server", port))
            .andExpect(status().isCreated)
            .andReturn().response.contentAsString
        return JsonPath.parse(response).read("$.id", Long::class.java)
    }

    private fun stopNativeServer(id: Long) {
        api().post("/api/server/$id/stop").andExpect(status().isOk)
        await().atMost(Duration.ofSeconds(5)).until {
            val response = api().get("/api/server/$id/status").andReturn().response.contentAsString
            JsonPath.read<String>(response, "$.status") == "OFF"
        }
    }

    private fun createServer(
        name: String,
        arguments: String,
        ports: String = "[]",
        queryType: String = "NONE",
        queryPort: Int? = null,
        queryScript: String? = null,
    ): Long {
        val response = api().postJson(
            path,
            requestJson(
                name,
                arguments,
                ports = ports,
                queryType = queryType,
                queryPort = queryPort,
                queryScript = queryScript,
            ),
        )
            .andExpect(status().isCreated)
            .andReturn().response.contentAsString
        return JsonPath.parse(response).read("$.id", Long::class.java)
    }

    private fun isOff(id: Long): Boolean {
        val response = api().get("$path/$id").andReturn().response.contentAsString
        return JsonPath.read<String>(response, "$.status") !in setOf("STARTING", "RUNNING", "STOPPING")
    }

    private fun requestJson(
        name: String,
        arguments: String,
        executable: Path = this.executable,
        ports: String = "[]",
        queryType: String = "NONE",
        queryPort: Int? = null,
        queryScript: String? = null,
    ) = """
        {"name": "$name", "executable": "$executable", "arguments": $arguments, "ports": $ports,
         "queryType": "$queryType", "queryPort": $queryPort, "queryScript": ${queryScript?.let { "\"$it\"" }},
         "workingDirectory": "$workingDirectory", "imageUrl": "https://example.com/image.png"}
    """.trimIndent()
}
