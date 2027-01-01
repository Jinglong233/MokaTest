# ============================================
# MokaTest 后端 - Docker 构建文件
# 适用：2C4G 服务器环境
# 说明：使用 Playwright 官方 Java 镜像作为运行基础，
#      已内置 Chrome 浏览器及所有系统依赖，无需额外安装
# ============================================

# ---- 阶段 1：构建 ----
FROM maven:3.9-eclipse-temurin-21 AS builder

WORKDIR /build

# 配置阿里云 Maven 镜像，加速依赖下载
RUN mkdir -p /root/.m2 && \
    echo '<?xml version="1.0" encoding="UTF-8"?>' > /root/.m2/settings.xml && \
    echo '<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0"' >> /root/.m2/settings.xml && \
    echo '        xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"' >> /root/.m2/settings.xml && \
    echo '        xsi:schemaLocation="http://maven.apache.org/SETTINGS/1.0.0 http://maven.apache.org/xsd/settings-1.0.0.xsd">' >> /root/.m2/settings.xml && \
    echo '  <mirrors>' >> /root/.m2/settings.xml && \
    echo '    <mirror>' >> /root/.m2/settings.xml && \
    echo '      <id>aliyunmaven</id>' >> /root/.m2/settings.xml && \
    echo '      <name>阿里云公共仓库</name>' >> /root/.m2/settings.xml && \
    echo '      <url>https://maven.aliyun.com/repository/public</url>' >> /root/.m2/settings.xml && \
    echo '      <mirrorOf>central</mirrorOf>' >> /root/.m2/settings.xml && \
    echo '    </mirror>' >> /root/.m2/settings.xml && \
    echo '  </mirrors>' >> /root/.m2/settings.xml && \
    echo '</settings>' >> /root/.m2/settings.xml

# 复制完整源码
# 不再逐模块 COPY pom：父 pom 里有 5 个 <module>（common/ai/automation/qa/starter），
# 漏一个 Maven 就报 "Child project pom.xml does not exist"，加模块时还得回来补行
COPY . .

# 打包（跳过测试，使用阿里云镜像）
# 已删 dependency:go-offline 预热：它比 package 多拉一整遍（全插件+全 scope），
# ACR 每次都是全新构建机、层缓存不复用，等于白下载，还容易在这步卡死
# -ntp：不刷屏下载进度；不用 -q：失败要能看到真正的报错
RUN mvn -s /root/.m2/settings.xml -B -ntp clean package -pl platform-starter -am -DskipTests

# ---- 阶段 2：运行 ----
# noble 版本内置 OpenJDK 21 + Chrome，与后端 release 21 匹配
FROM mcr.azure.cn/playwright/java:v1.52.0-noble

WORKDIR /app

# 设置容器 locale 为 UTF-8，避免中文文件名乱码
ENV LANG=C.UTF-8
ENV LC_ALL=C.UTF-8

# playwright/java 运行镜像不带 Node/npm，从 node:22-slim 拷入 Node 22 与 npm（MCP 进程通过 PATH 中的 node 启动）
COPY --from=node:22-slim /usr/local/bin/node /usr/local/bin/node
COPY --from=node:22-slim /usr/local/lib/node_modules /usr/local/lib/node_modules
RUN ln -s /usr/local/lib/node_modules/npm/bin/npm-cli.js /usr/local/bin/npm \
  && ln -s /usr/local/lib/node_modules/npm/bin/npx-cli.js /usr/local/bin/npx

# 预装锁定版 Playwright MCP，避免容器运行期联网 npm install 失败（MCP_RUNTIME_DIR 需对运行用户可写）
RUN mkdir -p /app/mcp-runtime \
  && cd /app/mcp-runtime \
  && npm init -y >/dev/null \
  && PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1 npm install --save-exact --no-audit --no-fund @playwright/mcp@0.0.88 \
  && chmod -R a+rwX /app/mcp-runtime
ENV MCP_RUNTIME_DIR=/app/mcp-runtime

# 复制构建好的 jar
COPY --from=builder /build/platform-starter/target/api.jar app.jar

# JVM 参数：按容器内存动态分配，2G 容器时堆约 1.2G
ENV JAVA_OPTS="\
  -server \
  -XX:+UseG1GC \
  -XX:MaxGCPauseMillis=200 \
  -XX:MaxRAMPercentage=60.0 \
  -XX:InitialRAMPercentage=40.0 \
  -XX:MinRAMPercentage=40.0 \
  -XX:+HeapDumpOnOutOfMemoryError \
  -XX:HeapDumpPath=/tmp/heapdump.hprof \
  -Djava.security.egd=file:/dev/./urandom \
  -Dfile.encoding=UTF-8 \
  -Dsun.jnu.encoding=UTF-8 \
  -Dspring.profiles.active=docker"

EXPOSE 7529

# 健康检查（Actuator health 端点，start-period 给 Playwright/Spring Boot 留足启动时间）
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
  CMD wget -qO- http://localhost:7529/api/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
