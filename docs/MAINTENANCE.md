# Maintenance classification

| Type | Meaning |
|---|---|
| Corrective | fix defects and security problems |
| Adaptive | change the app to keep working when its environment changes |
| Perfective | improve or extend working software (features, performance, usability) |
| Preventive | reduce future problems (refactoring, tests, automation) |

## Corrective

1. **Validate registration input.** `/register` accepts blank or very weak
   passwords and malformed emails (listed in the technical debt register). Add
   checks (email format, password length at least 8) with tests and a clear
   error message on the form.
2. **Rotate the session id on login.** The app keeps the same session id before
   and after login, which allows session fixation. Call `changeSessionId()` when a
   user logs in or registers, and add a test that the id changes.

## Adaptive

1. **Upgrade Java and Spring Boot.** The project is on Java 17 and Spring Boot
   3.3, which will leave support. Flyway already logs a warning that the H2 version is newer
   than its tested range. Upgrade the Boot parent, Flyway and H2 together, run the
   full test suite, then redeploy.
2. **Move from H2 to PostgreSQL when hosting changes.** H2 as a file only works for
   one instance. A managed PostgreSQL would need the JDBC driver, a second
   compose service or a cloud database URL, and a review of the SQL in the
   migrations for PostgreSQL differences (identity columns, the seed script).

## Perfective

1. **Persist notifications and show comments.** Notifications live in memory
   and disappear on restart, and the schema already has comments and exercise
   tables that the UI does not use. Save notifications in a table and add
   comments on posts.
2. **Paginate the feed and add search for friends.** The feed returns the latest
   50 posts only. Add "load more" with paging in the query, and a user search so
   people do not need to know an exact email. Measure response time before and after.

## Preventive

1. **Tighten the quality gates in CI.** Checkstyle only fails the build on errors
   today and some Javadoc warnings remain. Fix the warnings, then make warnings
   fail the build, and add SpotBugs and PMD to the pipeline so new problems are
   caught in pull requests.
2. **Automate dependency updates and add tests for weak spots.** Turn on
   Dependabot for Maven and GitHub Actions so security updates arrive as pull
   requests. Raise coverage where it is lowest (AuthController redirects and the
   unused entity classes) and refactor the repeated ownership checks in the
   services into one helper.
