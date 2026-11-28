# Nimatiq Build Runner — Container Linux Isolado com Android SDK 36.1, JDK 21, Gradle 9.3.1, NDK, CMake & Ninja
FROM eclipse-temurin:21-jdk-jammy

ENV DEBIAN_FRONTEND=noninteractive \
    ANDROID_HOME=/opt/android-sdk \
    ANDROID_SDK_ROOT=/opt/android-sdk \
    ANDROID_NDK_HOME=/opt/android-sdk/ndk/27.1.12297006 \
    GRADLE_VERSION=9.3.1 \
    PORT=8080

RUN apt-get update && apt-get install -y --no-install-recommends \
    bash curl wget git unzip zip tar xz-utils ca-certificates \
    python3 python3-pip nodejs npm cmake ninja-build build-essential \
    openssh-client rsync jq file tree \
    && rm -rf /var/lib/apt/lists/*

# Instalar Android Command Line Tools
RUN mkdir -p ${ANDROID_HOME}/cmdline-tools && \
    curl -fsSL https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip -o /tmp/cmdline.zip && \
    unzip -q /tmp/cmdline.zip -d ${ANDROID_HOME}/cmdline-tools && \
    mv ${ANDROID_HOME}/cmdline-tools/cmdline-tools ${ANDROID_HOME}/cmdline-tools/latest && \
    rm /tmp/cmdline.zip

ENV PATH="${ANDROID_HOME}/cmdline-tools/latest/bin:${ANDROID_HOME}/platform-tools:/opt/gradle/bin:${PATH}"

RUN yes | sdkmanager --licenses && \
    sdkmanager \
      "platform-tools" \
      "platforms;android-35" \
      "platforms;android-36" \
      "platforms;android-36.1" \
      "build-tools;35.0.0" \
      "build-tools;36.0.0" \
      "ndk;27.1.12297006" \
      "cmake;3.22.1"

# Instalar Gradle global
RUN curl -fsSL https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip -o /tmp/gradle.zip && \
    unzip -q /tmp/gradle.zip -d /opt && \
    mv /opt/gradle-${GRADLE_VERSION} /opt/gradle && \
    rm /tmp/gradle.zip

WORKDIR /runner
COPY package.json server.js ./
RUN npm install --omit=dev && mkdir -p /workspaces

EXPOSE 8080
CMD ["node", "server.js"]
