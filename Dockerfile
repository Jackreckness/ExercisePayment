# One Dockerfile for all four applications:
#   docker build --build-arg MODULE=payment-service -t payment-service .

# --- build: compiles every module once; the layer is shared by all four images ---
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY . .
# Tests run in the pipeline, before the image is built.
RUN ./gradlew --no-daemon bootJar \
 && mkdir jars && find . -path '*/build/libs/*.jar' -exec cp {} jars/ \;

# --- runtime ---
FROM eclipse-temurin:25-jre
ARG MODULE
WORKDIR /app

RUN groupadd --system --gid 10001 app \
 && useradd --system --uid 10001 --gid app --no-create-home app

COPY --from=build /workspace/jars/${MODULE}-*.jar app.jar

USER 10001:10001

ENV TZ=Pacific/Auckland

# Size the heap from the container's memory limit rather than the node's.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
