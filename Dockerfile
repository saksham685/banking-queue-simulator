FROM openjdk:17-jdk-slim
WORKDIR /app
COPY . .
RUN javac -cp src -d bin src/banking/*.java
EXPOSE 8080
CMD ["java", "-cp", "bin", "banking.Main"]
