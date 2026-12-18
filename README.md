# PanamaMatrix

**Off-Heap Quantitative Pricing Engine**

A Java project scaffold for exploring financial pricing calculations, memory management, and (in a later phase) Java Project Panama's Foreign Function & Memory API.

## Current status

This repository contains the initial Maven project structure and starter classes. Pricing logic, off-heap memory handling, APIs, and database integration are not implemented yet.

## Requirements

- JDK 21 or later for the starter project
- Apache Maven 3.9+ (or use the Maven wrapper if added later)
- Git

> Note: The stable Foreign Function & Memory API is available from JDK 22. When implementing the Project Panama/off-heap module, install JDK 22 or later and update `maven.compiler.release` in `pom.xml` to the installed supported version.

## Project structure

```text
src/main/java/com/panamamatrix/
├── Main.java
├── model/
├── pricing/
├── memory/
├── service/
└── util/
src/test/java/com/panamamatrix/
docs/
```

## Run

From the project root:

```bash
mvn clean compile
mvn exec:java -Dexec.mainClass="com.panamamatrix.Main"
```

If the `exec` command is not available, run the compiled class from your IDE, or add the Maven Exec Plugin to `pom.xml`.

## Planned modules

1. Input model and validation
2. Pricing calculation module
3. Off-heap memory module using the Foreign Function & Memory API
4. Service layer to coordinate calculations
5. Unit tests and performance comparisons

Only describe features as completed after they have been implemented and tested.
