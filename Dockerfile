# Base images are pinned by digest; Dependabot (docker ecosystem) proposes updates.

# --- Node toolchain for the frontend build ---
FROM node:26.15.1-bookworm-slim@sha256:91800df00693b328158b9ed5ed77eb28d63afdba500fed37789eed57dc17e214 AS node

# --- Build ---
FROM eclipse-temurin:25-jdk@sha256:ce2ef9d2d67a68de5e196d4de9d743327c44a10b57fe02ec39f572c652cacfd3 AS build

COPY --from=node /usr/local/bin/node /usr/local/bin/node
COPY --from=node /usr/local/lib/node_modules /usr/local/lib/node_modules
RUN ln -s ../lib/node_modules/npm/bin/npm-cli.js /usr/local/bin/npm \
    && ln -s ../lib/node_modules/npm/bin/npx-cli.js /usr/local/bin/npx

WORKDIR /app

# Build scripts first: the Gradle distribution, Gradle dependencies and node_modules land in a layer
# that is rebuilt only when these files change, not on every source change
COPY ./gradlew ./settings.gradle ./build.gradle ./gradle.properties /app/
COPY ./gradle /app/gradle
COPY ./backend/build.gradle /app/backend/
COPY ./frontend/build.gradle ./frontend/package.json ./frontend/package-lock.json /app/frontend/
# sed: fix CRLF line endings in gradlew (Windows checkouts)
RUN sed -i -e 's/\r$//' ./gradlew \
    && ./gradlew :backend:dependencies :frontend:appNpmInstall > /dev/null

COPY ./openapi /app/openapi
COPY ./frontend /app/frontend
COPY ./backend /app/backend

RUN ./gradlew :backend:bootJar

# --- Custom minimal JRE via jlink ---
FROM eclipse-temurin:25-jdk@sha256:ce2ef9d2d67a68de5e196d4de9d743327c44a10b57fe02ec39f572c652cacfd3 AS jre-build

COPY --from=build /app/backend/build/libs/app.jar /app.jar
RUN jlink \
      --add-modules java.base,java.compiler,java.desktop,java.instrument,java.management,java.naming,java.net.http,java.prefs,java.rmi,java.scripting,java.security.jgss,java.security.sasl,java.sql,java.sql.rowset,java.xml,java.xml.crypto,jdk.attach,jdk.crypto.ec,jdk.httpserver,jdk.jfr,jdk.management,jdk.naming.dns,jdk.naming.rmi,jdk.net,jdk.unsupported,jdk.unsupported.desktop \
      --strip-debug --no-man-pages --no-header-files \
      --compress=zip-9 --output /jre

# --- Runtime image ---
FROM cm2network/steamcmd:latest@sha256:45f6515d6c4dcde659c9ad6872bdbeacd1bf5c4e7f241829c4d2f28fb5eda581 AS runtime

COPY --from=jre-build /jre /opt/java/openjdk
ENV JAVA_HOME=/opt/java/openjdk
ENV PATH="${JAVA_HOME}/bin:${PATH}"

# The container starts as root so the entrypoint can remap the steam user to
# the operator's uid/gid and migrate mounted data ownership, then drops to
# the steam user via gosu before launching the JVM.
USER root
RUN dpkg --add-architecture i386 \
    && apt-get update \
    && apt-get install -y --no-install-recommends \
          lib32gcc-s1 \
          lib32stdc++6 \
          libcap2 \
          expect \
          gosu \
          libtbbmalloc2 \
          libavahi-client3 \
          libatomic1 \
    && apt-get clean autoclean \
    && apt-get autoremove --yes \
    && rm -rf /var/lib/apt/lists/* /var/cache/apt/archives/*

# /home/steam (incl. steamcmd) is already owned by steam in the base image; only chown what is added here.
# A recursive chown would duplicate the whole home directory into a new layer.
WORKDIR /home/steam
COPY --chown=steam:steam ./config/application-docker.properties /home/steam/config/application.properties
COPY --chown=steam:steam --from=build /app/backend/build/libs/app.jar /home/steam/app.jar
COPY ./docker-entrypoint.sh /usr/local/bin/docker-entrypoint.sh
RUN chmod +x /usr/local/bin/docker-entrypoint.sh

ENV LANG="en_US.UTF-8"
ENV LANGUAGE="en_US.UTF-8"
ENV LC_ALL="en_US.UTF-8"

ENV STEAMCMD_PATH=/home/steam/steamcmd/steamcmd.sh
ENV DIRECTORY_SERVERS=/home/steam/armaservermanager/servers
ENV DIRECTORY_MODS=/home/steam/armaservermanager/mods
ENV DIRECTORY_LOGS=/home/steam/armaservermanager/logs

EXPOSE 8080/tcp
# start-period covers the first start, when Flyway migrates an empty database
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
    CMD curl -fs "http://localhost:${SERVER_PORT:-8080}/actuator/health" > /dev/null || exit 1
ENTRYPOINT ["/usr/local/bin/docker-entrypoint.sh"]
CMD ["java", "-jar", "./app.jar"]
