FROM quay.io/keycloak/keycloak:latest AS builder

ENV KC_DB=dev-file
ENV KC_HEALTH_ENABLED=true

WORKDIR /opt/keycloak
RUN /opt/keycloak/bin/kc.sh build

FROM quay.io/keycloak/keycloak:latest
COPY --from=builder /opt/keycloak/ /opt/keycloak/
COPY realm-export.json /opt/keycloak/data/import/realm-export.json

ENV KC_DB=dev-file
ENV KC_HEALTH_ENABLED=true
ENV KC_HTTP_ENABLED=true
ENV KC_PROXY_HEADERS=xforwarded
ENV KC_HOSTNAME_STRICT=false

EXPOSE 8080

ENTRYPOINT ["/bin/sh", "-c", "export JAVA_OPTS_APPEND='-Xms32m -Xmx144m -XX:MaxMetaspaceSize=200m -XX:ReservedCodeCacheSize=48m -Xss256k'; exec /opt/keycloak/bin/kc.sh start --optimized --cache=local --import-realm --http-port=${PORT:-8080}"]
