# ==============================================================================
# ESTÁGIO 1: BUILD & CACHE
# Objetivo: Baixar dependências e compilar o código.
# ==============================================================================
FROM maven:3.9.6-eclipse-temurin-17-alpine AS builder

WORKDIR /build

# 1. Otimização de Cache: Copiamos APENAS o pom.xml primeiro.
# Se você não alterou dependências, o Docker usa o cache desta camada e não baixa nada.
COPY pom.xml .

# Baixa as dependências e plugins para o cache local do container
RUN mvn dependency:go-offline -B

# 2. Agora copiamos o código fonte
COPY src ./src

# 3. Compilação (Pulando testes, pois assumimos que o CI já rodou os testes antes)
RUN mvn clean package -DskipTests

# 4. Extração de Camadas (Layered JAR)
# O Spring Boot separa: dependências, loader e código da aplicação em pastas diferentes
# Isso otimiza drasticamente o build e o startup.
RUN java -Djarmode=layertools -jar target/*.jar extract

# ==============================================================================
# ESTÁGIO 2: RUNTIME (PRODUÇÃO)
# Objetivo: Uma imagem leve apenas com o JRE para rodar a aplicação.
# ==============================================================================
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# 1. Segurança: Cria um grupo e usuário 'spring' para não rodar como root
# Se um hacker invadir o container, ele terá permissões limitadas.
RUN addgroup -S spring && adduser -S spring -G spring

# 2. Copia as camadas extraídas no estágio anterior
# A ordem importa: dependências mudam menos, código muda mais.
COPY --from=builder /build/dependencies/ ./
COPY --from=builder /build/spring-boot-loader/ ./
COPY --from=builder /build/snapshot-dependencies/ ./
COPY --from=builder /build/application/ ./

# 3. Define o usuário para execução
USER spring:spring

# 4. Configurações de Ambiente Padrão (Podem ser sobrescritas no docker-compose/k8s)
ENV SERVER_PORT=8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=50.0"

# Expor a porta
EXPOSE 8080

# 5. Entrypoint Otimizado
# Usamos o JarLauncher do Spring Boot em vez de "java -jar".
# É mais rápido pois não precisa descompactar o JAR em tempo de execução.
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]