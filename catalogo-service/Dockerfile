# ===== ETAPA 1: construir o programa =====
# Imagem que ja tem Maven e Java 21 instalados
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Copia so o pom.xml e baixa as bibliotecas (esta parte fica em cache)
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# Copia o codigo e gera o .jar
COPY src ./src
RUN mvn -B -q package -DskipTests

# ===== ETAPA 2: imagem final, menor e so com o necessario para rodar =====
FROM eclipse-temurin:21-jre
WORKDIR /app

# Pega o .jar pronto da etapa 1
COPY --from=build /build/target/*.jar app.jar

# Limita a memoria do Java (o plano gratuito tem so 512 MB!)
ENV JAVA_TOOL_OPTIONS="-Xmx192m -Xss512k -XX:MaxMetaspaceSize=128m -XX:+UseSerialGC -XX:TieredStopAtLevel=1"

# Comando que roda quando o container inicia
ENTRYPOINT ["java", "-jar", "app.jar"]