# EscapeHub σε Docker (εβδ. 6).
# Φτιάχνεται με:  docker build -t escapehub .     (ή αυτόματα από το docker compose)
# Δύο στάδια: στο πρώτο μεταγλωττίζουμε με το JDK, στο δεύτερο μένει μόνο ό,τι χρειάζεται για να τρέξει.

# ---------- Στάδιο 1: μεταγλώττιση ----------
FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY . .
# το mkdir: αν δεν υπάρχει ακόμα ο φάκελος snapshots, να μη σπάσει το επόμενο στάδιο
RUN mkdir -p snapshots && javac -encoding UTF-8 -d out $(find src -name "*.java")

# ---------- Στάδιο 2: εκτέλεση ----------
FROM eclipse-temurin:17-jre
WORKDIR /app

# Ο JDBC driver της MySQL κατεβαίνει από το Maven Central (δεν χρειάζεται να είναι στο repo)
ADD https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/8.4.0/mysql-connector-j-8.4.0.jar /app/driver/mysql-connector-j.jar

COPY --from=build /src/out ./out
COPY --from=build /src/missions ./missions
COPY --from=build /src/snapshots ./snapshots

# Ποια έκδοση είναι (τη δίνει το release workflow, π.χ. v0.6.0, το commit και την ώρα). Φαίνεται κάτω σε κάθε σελίδα και στο /version.
ARG VERSION=dev
ARG COMMIT
ARG BUILT
RUN printf 'version=%s\ncommit=%s\nbuilt=%s\n' "$VERSION" "$COMMIT" "$BUILT" > version.properties
LABEL org.opencontainers.image.source="https://github.com/ChristosSoupiadis/Project-EscapeHub" \
      org.opencontainers.image.description="EscapeHub - ομαδικό escape room (εργασία εξαμήνου)" \
      org.opencontainers.image.version="$VERSION"

# Στο container: κατευθείαν web server, που ακούει σε όλες τις διευθύνσεις (όχι μόνο localhost)
ENV ESCAPEHUB_MODE=web \
    ESCAPEHUB_HOST=0.0.0.0 \
    ESCAPEHUB_PORT=8080
EXPOSE 8080
# Ασφάλεια: η εφαρμογή ΔΕΝ τρέχει ως root μέσα στο container, αλλά ως απλός χρήστης «escapehub».
# Αν κάποιος βρει κενό ασφαλείας στην εφαρμογή, δεν έχει δικαιώματα διαχειριστή στο container.
RUN groupadd --system escapehub && useradd --system --gid escapehub --home /app escapehub \
    && mkdir -p /app/data && chown -R escapehub:escapehub /app
USER escapehub

# Αν δεν υπάρχει βάση, τα δεδομένα πάνε στο /app/data (κρατιούνται σε volume)
VOLUME /app/data

# Έλεγχος υγείας: κάθε 30 δευτ. το Docker καλεί το /health (μέσα από τη main, με «--health»).
# Στο «docker ps» φαίνεται healthy / unhealthy. Το start-period δίνει χρόνο να φορτώσουν οι αποστολές.
HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
    CMD ["java", "-cp", "out", "escapehub.Main", "--health"]

CMD ["java", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-cp", "out:driver/*", "escapehub.Main", "--web"]