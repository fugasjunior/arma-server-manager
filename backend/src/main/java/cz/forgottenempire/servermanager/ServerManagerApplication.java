package cz.forgottenempire.servermanager;

import cz.forgottenempire.servermanager.additionalserver.AdditionalServerProperties;
import cz.forgottenempire.servermanager.common.DirectoryProperties;
import cz.forgottenempire.servermanager.common.SteamCmdProperties;
import cz.forgottenempire.servermanager.security.AuthProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@SpringBootApplication
@EnableScheduling
@EnableCaching
@EnableTransactionManagement
@EnableConfigurationProperties({AuthProperties.class, DirectoryProperties.class, SteamCmdProperties.class,
        AdditionalServerProperties.class})
public class ServerManagerApplication {

    static void main(String[] args) {
        SpringApplication.run(ServerManagerApplication.class, args);
    }
}
