# INSTEAD Launcher — Android build environment.
#
# Build the app without polluting the host machine:
#
#   docker build -t instead-builder docker/
#   docker run --rm \
#       -v "$PWD":/workspace \
#       -v "$PWD/docker/local.properties.docker:/workspace/local.properties:ro" \
#       -v "$HOME/.gradle-docker":/home/build \
#       instead-builder \
#       ./gradlew --no-daemon :instead:downloadDependencies assembleDebug
#
# Or use the wrapper script in this directory (builds the image on first run
# and sets up all mounts for you, including the Gradle cache):
#
#   ./docker/build.sh                            # default gradle build
#   ./docker/build.sh ./gradlew assembleDebug    # arbitrary gradle command
#   ./docker/build.sh opencode                   # run the opencode agent
#   ./docker/build.sh bash                       # interactive shell
#   ./docker/build.sh --rebuild                  # force a rebuild of the image
#
# The script runs the container with --user "$(id -u):$(id -g)" plus the
# cimg SDK group (circleci, gid 1002), so the user inside matches the user
# that launched the container and can still read the preinstalled SDK/NDK.
# Project files created under /workspace (build outputs, downloaded native
# sources) stay owned by the host user instead of root. The ~/.gradle-docker
# mount becomes the container's HOME: GRADLE_USER_HOME (=~/.gradle) and
# ~/.android (debug keystore is generated once and reused) live there and
# persist.
#
# local.properties is gitignored (absent from a fresh clone), so AGP normally
# picks up ANDROID_HOME inside the container. When mounting the working tree,
# the host's local.properties would point sdk.dir at the host SDK and break
# the build — the second mount above overlays it with local.properties.docker,
# which sets sdk.dir to the container's /opt/android-sdk instead.

# Base image already includes Android SDK + NDK (NDK 29.0.14206865, Android 36,
# build-tools 36.0.0) compatible with gradle/libs.versions.toml.
FROM cimg/android:2026.12.1-ndk

ENV DEBIAN_FRONTEND=noninteractive

# Project requires JDK 25; cimg installs it but defaults to JDK 21.
RUN sudo update-java-alternatives -s java-1.25.0-openjdk-amd64 || true
ENV JAVA_HOME=/usr/lib/jvm/java-1.25.0-openjdk-amd64
ENV JDK_HOME=$JAVA_HOME
ENV JRE_HOME=$JAVA_HOME
ENV PATH="$JAVA_HOME/bin:$PATH"

# Keep SDK at the path expected by docker/local.properties.docker and build.sh.
ENV ANDROID_HOME=/opt/android-sdk
ENV ANDROID_SDK_ROOT=$ANDROID_HOME
RUN sudo ln -sfn /home/circleci/android-sdk "$ANDROID_HOME"
ENV PATH="$PATH:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools"

# The container runs as the host user (see --user in docker/build.sh), so give
# it a writeable HOME. On the host this whole directory is bound from
# ~/.gradle-docker (Gradle cache + ~/.android), but keep it 0777 in the image
# so the container also works without that mount.
ENV HOME=/home/build
ENV GRADLE_USER_HOME=$HOME/.gradle
RUN sudo mkdir -p "$HOME" && sudo chmod 0777 "$HOME"

# System dependencies:
#   make / g++   — LuaJIT is cross-compiled via GNU make with the NDK toolchain
#   gcc-multilib — 32-bit host C compiler required for the armeabi-v7a/x86 ABIs
RUN sudo apt-get update && sudo apt-get install -y --no-install-recommends \
        g++-multilib \
        gcc-multilib \
        libc6-dev-i386 \
        make \
    && sudo rm -rf /var/lib/apt/lists/*

# CMake versions required by the project (AGP default 3.22.1 + module-pinned 3.31.0).
RUN yes | sdkmanager --licenses >/dev/null 2>&1 || true \
    && sdkmanager "cmake;3.22.1" "cmake;3.31.0"

# Allow the circleci group (gid 1002, passed via --group-add in build.sh)
# to traverse /home/circleci and write new SDK components/licenses without
# a slow recursive chmod across the entire NDK.
RUN sudo chmod g+x /home/circleci \
    && sudo chmod g+w /home/circleci/android-sdk \
    && sudo mkdir -p /home/circleci/android-sdk/{licenses,build-tools,platforms,cmake,ndk,extras} \
    && sudo chgrp 1002 /home/circleci/android-sdk /home/circleci/android-sdk/{licenses,build-tools,platforms,cmake,ndk,extras} \
    && sudo chmod g+w /home/circleci/android-sdk/{licenses,build-tools,platforms,cmake,ndk,extras}


# opencode CLI (standalone binary; no Node.js needed). The wrapper script runs
# the container as the host user, so opencode must live in a world-readable
# location instead of /root.
# Bump OPENCODE_UPDATE (e.g. --build-arg OPENCODE_UPDATE=$(date +%s)) to
# force-refresh this layer without rebuilding the whole image.
ARG OPENCODE_UPDATE=0
RUN curl -fsSL https://opencode.ai/install | bash \
    && sudo mv "$HOME/.opencode" /opt/opencode \
    && sudo ln -sf /opt/opencode/bin/opencode /usr/local/bin/opencode

# The project root on the host is mounted here via `-v`.
WORKDIR /workspace