FROM eclipse-temurin:17-jdk-jammy
WORKDIR /app
COPY . .
RUN mkdir -p bin && find src -name "*.java" > sources.txt && javac -cp src -d bin @sources.txt
EXPOSE 8080
ENV PORT=8080
CMD ["java", "-cp", "bin", "banking.Main"]
