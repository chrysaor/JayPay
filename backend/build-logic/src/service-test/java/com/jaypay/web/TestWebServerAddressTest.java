package com.jaypay.web;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.actuate.autoconfigure.web.server.ManagementContextAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.servlet.autoconfigure.actuate.web.ServletManagementContextAutoConfiguration;
import org.springframework.boot.tomcat.autoconfigure.actuate.web.server.TomcatServletManagementContextAutoConfiguration;
import org.springframework.boot.tomcat.autoconfigure.servlet.TomcatServletWebServerAutoConfiguration;
import org.springframework.context.annotation.Configuration;

import java.net.BindException;
import java.net.InetAddress;
import java.net.ServerSocket;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TestWebServerAddressTest {

    @ParameterizedTest
    @CsvSource({"server.port, management.server.port", "management.server.port, server.port"})
    void failsToStartOnAPortAnotherProcessHoldsOnTheLoopbackAddress(String takenPort, String freePort) throws Exception {
        try (ServerSocket otherProcess = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))) {
            SpringApplication application = new SpringApplication(WebAndManagementServers.class);
            application.setBannerMode(Banner.Mode.OFF);

            assertThatThrownBy(() -> application.run("--" + takenPort + "=" + otherProcess.getLocalPort(), "--" + freePort + "=0").close())
                    .hasRootCauseInstanceOf(BindException.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration({TomcatServletWebServerAutoConfiguration.class, ManagementContextAutoConfiguration.class,
            ServletManagementContextAutoConfiguration.class, TomcatServletManagementContextAutoConfiguration.class})
    static class WebAndManagementServers {
    }
}
