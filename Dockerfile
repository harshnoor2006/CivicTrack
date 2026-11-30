FROM eclipse-temurin:21-jdk AS build

ENV HOME=/app
WORKDIR $HOME
COPY . $HOME

# Ensure Linux executable permission on mvnw when pushed from Windows
RUN chmod +x mvnw && ./mvnw -B clean package -DskipTests -Dvaadin.productionMode=true

# Extract Spring Boot layers for smaller, faster container images
RUN cp target/*.jar application.jar && \
    java -Djarmode=tools -jar application.jar extract --layers --destination extracted

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app && \
    mkdir -p /app/uploads /application/data && \
    chown -R app:app /app/uploads /application

USER app
WORKDIR /application
COPY --from=build /app/extracted/dependencies/ ./
COPY --from=build /app/extracted/spring-boot-loader/ ./
COPY --from=build /app/extracted/snapshot-dependencies/ ./
COPY --from=build /app/extracted/application/ ./

ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080

# Use up to 75% of container memory limit (helpful on 512 MB cloud tiers)
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "application.jar"]
