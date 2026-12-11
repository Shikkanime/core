# syntax=docker/dockerfile:1.7

# One build for every module: the application images differ only by the distribution they copy, so
# a change to one module rebuilds only the cheap final stages of the others.
FROM eclipse-temurin:25-jdk-alpine AS builder

WORKDIR /src

COPY gradlew gradle.properties settings.gradle.kts ./
COPY gradle ./gradle
COPY buildSrc ./buildSrc
COPY models ./models
COPY media ./media
COPY database ./database
COPY api ./api
COPY site ./site
COPY admin ./admin
COPY jobs ./jobs
# The compiled interface, packaged as the `webapp` resource of the admin module. The `Admin web app`
# CI job builds it from the Flutter stable channel: no image carries the SDK, and the artifact is
# architecture-independent, so both platform builds reuse the same one.
COPY admin/webapp-dist /opt/webapp
ENV WEB_APP_DIST=/opt/webapp
RUN chmod +x gradlew

# The build resolves the private framework snapshot from GitHub Packages.
ARG GITHUB_ACTOR
ARG GITHUB_TOKEN
RUN --mount=type=cache,target=/root/.gradle \
    GITHUB_ACTOR="${GITHUB_ACTOR}" GITHUB_TOKEN="${GITHUB_TOKEN}" \
    ./gradlew --no-daemon installDist

# Runtime image: a jlink-trimmed JRE carrying only the JDK modules the applications reach, instead
# of a full distribution.
FROM eclipse-temurin:25-jdk-alpine AS jre
RUN jlink \
        --add-modules java.base,java.desktop,java.instrument,java.logging,java.management,java.naming,\
java.net.http,java.security.jgss,java.sql,java.xml,jdk.crypto.ec,jdk.management,jdk.unsupported,\
jdk.zipfs \
        --strip-debug --no-header-files --no-man-pages --compress=zip-6 \
        --output /opt/jre

# Shared JRE and native image runtime used by every module image and by media-check.
FROM alpine:3.22 AS jre-runtime

ENV JAVA_HOME=/opt/java \
    PATH=/opt/java/bin:$PATH \
    LANG=C.UTF-8 \
    JAVA_OPTS="-Djava.awt.headless=true --enable-native-access=ALL-UNNAMED"

COPY --from=jre /opt/jre /opt/java

WORKDIR /app

RUN apk add --no-cache libwebp \
    && addgroup -S app \
    && adduser -S -G app app \
    && mkdir -p /app/data \
    && chown -R app:app /app

FROM jre-runtime AS runtime
COPY --from=builder /src/database/build/install/database ./database
COPY entrypoint.sh /usr/local/bin/entrypoint.sh
RUN chmod +x /usr/local/bin/entrypoint.sh
USER app

ENTRYPOINT ["/usr/local/bin/entrypoint.sh"]

FROM runtime AS api
ENV MODULE_NAME=api
COPY --from=builder --chown=app:app /src/api/build/install/api ./api
RUN rm -f ./api/bin/*.bat

FROM runtime AS site
ENV MODULE_NAME=site
COPY --from=builder --chown=app:app /src/site/build/install/site ./site
RUN rm -f ./site/bin/*.bat

FROM runtime AS admin
ENV MODULE_NAME=admin
COPY --from=builder --chown=app:app /src/admin/build/install/admin ./admin
RUN rm -f ./admin/bin/*.bat

FROM runtime AS jobs
ENV MODULE_NAME=jobs
COPY --from=builder --chown=app:app /src/jobs/build/install/jobs ./jobs
RUN rm -f ./jobs/bin/*.bat

# The schema provisioner alone, for a deployment that migrates the database before rolling out an
# application image.
FROM runtime AS database
ENV MODULE_NAME=database

# Standalone verification stages for native ImageIO codecs inside the exact production runtime
# (not pushed as a release image).
FROM eclipse-temurin:25-jdk-alpine AS media-builder
WORKDIR /src
COPY gradlew gradle.properties settings.gradle.kts ./
COPY gradle ./gradle
COPY buildSrc ./buildSrc
COPY models ./models
COPY media ./media
# Gradle 9 requires every subproject directory declared in settings.gradle.kts to exist.
RUN mkdir -p database jobs api admin site && chmod +x gradlew
ARG GITHUB_ACTOR
ARG GITHUB_TOKEN
RUN --mount=type=cache,target=/root/.gradle \
    GITHUB_ACTOR="${GITHUB_ACTOR}" GITHUB_TOKEN="${GITHUB_TOKEN}" \
    ./gradlew --no-daemon :media:installDist

FROM jre-runtime AS media-check
COPY --from=media-builder --chown=app:app /src/media/build/install/media/lib ./media/lib
USER app
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -cp '/app/media/lib/*' fr.shikkanime.media.MediaSelfCheckKt"]
