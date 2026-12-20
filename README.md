# LHM Manage Treatment Course

Applied Software Engineering 2 – Java 17, Maven and JUnit 5.

This project implements the Manage Treatment Course use case from ASE1. It covers treatment planning, medical history review, cost estimates, client approval, practitioner allocation, amendments, completion and payment. The Bridge pattern separates treatment charges from payment methods.

The project uses sample data and simulated integrations. It does not connect to a real hospital or insurance system.

## Project structure

- `src/main/java/lhmmanagetreatment` – application classes and console demonstration.
- `src/test/java/lhmmanagetreatment` – JUnit tests and verification scenarios.
- `docs` – ASE1 traceability, OCL business rules and maintenance notes.

## Build and testing

The project uses Maven and is compatible with Apache NetBeans and JDK 17. The main class is `lhmmanagetreatment.Main`. The automated tests are in `TreatmentCourseTest` and use the checks in `ScenarioChecks`.
