# Tariff Flat-File → IBM AS400 Loader

Production-ready Spring Batch application that reads a **2M+ line fixed-length flat file**
and bulk-inserts records into an **IBM AS400 / DB2 for i** database.

**Stack:** Spring Boot 2.7.18 · Java 8 · Spring Batch · JDBC (jt400) · H2 (batch metadata)

---

## Project Structure

```
tariff-loader/
├── pom.xml
├── src/main/
│   ├── java/com/tariff/loader/
│   │   ├── TariffLoaderApplication.java       ← Entry point
│   │   ├── batch/
│   │   │   ├── TariffLineMapper.java          ← ★ EDIT THIS: your field positions
│   │   │   ├── TariffItemWriter.java          ← JDBC batch writer to AS400
│   │   │   └── JobController.java             ← REST API (trigger/monitor)
│   │   ├── config/
│   │   │   ├── DataSourceConfig.java          ← Dual datasource (H2 + AS400)
│   │   │   └── BatchConfig.java               ← Spring Batch job wiring
│   │   ├── model/
│   │   │   └── TariffRecord.java              ← ★ EDIT THIS: your fields
│   │   ├── service/
│   │   │   └── JobLauncherService.java        ← Scheduled + manual trigger
│   │   └── util/
│   │       └── FixedLengthParser.java         ← Fixed-length line parser
│   └── resources/
│       ├── application.yml                    ← ★ EDIT THIS: your config
│       └── db/as400_ddl.sql                   ← Run once on AS400
└── src/test/
    └── FixedLengthParserTest.java
```

---

## Quick Start

### 1. Install the jt400 JDBC Driver

```bash
mvn install:install-file \
  -Dfile=/path/to/jt400.jar \
  -DgroupId=net.sf.jt400 \
  -DartifactId=jt400 \
  -Dversion=10.7 \
  -Dpackaging=jar
```

### 2. Create the AS400 table

Run `src/main/resources/db/as400_ddl.sql` on your AS400:

```sql
-- In iSeries Navigator or STRSQL:
CREATE TABLE TARLIB.TARICDATA ( ... );
```

### 3. Configure the application

Edit `src/main/resources/application.yml`:

```yaml
# AS400 connection
as400:
  datasource:
    url: jdbc:as400://192.168.1.100/TARLIB;naming=system;errors=full
    username: MYUSER
    password: MYPASS

# File location
loader:
  file:
    path: /data/tariff/taric_flat.txt
    line-length: 300          # ← YOUR actual fixed-line length

  batch:
    chunk-size: 5000          # Records per DB commit
    thread-pool-size: 4       # Parallel writer threads
```

### 4. Define YOUR field layout

Edit `TariffLineMapper.java` — update the PARSER definition:

```java
private static final FixedLengthParser PARSER = FixedLengthParser.builder()
    .field("commodityCode",   0,  10)   // start=0, length=10
    .field("hsCode",         10,   8)   // start=10, length=8
    .field("description",    18, 100)   // ...
    // add all your fields here
    .build();
```

Then update `TariffRecord.java` to match, and update the INSERT SQL in `TariffItemWriter.java`.

### 5. Build and run

```bash
mvn clean package -DskipTests
java -jar target/tariff-loader-1.0.0.jar
```

### 6. Trigger the job

```bash
# Manual trigger via REST
curl -X POST http://localhost:8080/api/batch/start

# Check status
curl http://localhost:8080/api/batch/latest
```

---

## Performance Tuning

| Parameter | Default | Effect |
|-----------|---------|--------|
| `chunk-size` | 5000 | Rows per DB commit. Increase for better throughput, decrease if AS400 journal is overwhelmed |
| `thread-pool-size` | 4 | Parallel write threads. Should be ≤ `maximum-pool-size / 2` |
| `maximum-pool-size` | 20 | HikariCP pool. AS400 is sensitive — keep ≤ 20 |

### Throughput Benchmarks (typical AS400 / network)

| Chunk Size | Threads | ~Records/min |
|------------|---------|-------------|
| 1,000 | 2 | ~30,000 |
| 5,000 | 4 | ~80,000 |
| 10,000 | 6 | ~120,000 |

At 80k records/min → **2M records ≈ 25 minutes**.

### AS400 Tips
- Run during off-peak hours (journal write load)
- Disable indexes on TARICDATA **before** load, rebuild **after**:
  ```sql
  -- Before load: no indexes except PK
  -- After load:
  CREATE INDEX TARLIB.IDX_TARIC_COMM ON TARLIB.TARICDATA (COMMODITY_CODE);
  ```
- Set `SEQONLY(*YES)` on the physical file if using DDS tables

---

## REST Endpoints

| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/api/batch/start` | Trigger job manually |
| `GET` | `/api/batch/latest` | Latest job execution status |
| `GET` | `/api/batch/status/{id}` | Specific job execution by ID |
| `GET` | `/actuator/health` | App health check |
| `GET` | `/actuator/metrics` | JVM / batch metrics |

---

## Monitoring

The app logs progress every 100,000 records:
```
Progress: 100,000 records written (step: tariffWorkerStep)
Progress: 200,000 records written (step: tariffWorkerStep)
...
TARIFF LOAD JOB FINISHED: COMPLETED
Records inserted : 2,145,678
Records skipped  : 3
Duration         : 1485s
Throughput       : 1444 rec/sec
```

---

## Scheduling

Default: every Sunday at 01:00 AM.

Change in `JobLauncherService.java`:
```java
@Scheduled(cron = "0 0 1 * * SUN")   // ← modify this cron expression
```

Or disable scheduled runs and call `/api/batch/start` from your own scheduler.
