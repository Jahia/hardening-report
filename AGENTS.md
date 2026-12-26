# Agent guide

`hardening-report` is a Jahia module that checks the security configuration of a running Jahia. It
reports each check as a probe of Server Availability Manager (SAM). It gives all of them in a
GraphQL report and in a screen of the Jahia administration. Read `README.md` first: the README holds the behaviour, the settings and the limits. This
guide does not repeat that text.

## Layout

The Java sources are in `src/main/java/org/jahia/community/hardeningreport/`.

| Package | Role |
| -- | -- |
| `checks` | One class for each check. `HardeningCheck` is the interface, `AbstractHardeningCheck` is the base class, and `Checks` lists the checks in the order of the report. `Configs` and `AddressLists` read the values of settings. |
| `facts` | What the checks read from Jahia. `JahiaFacts` is the facade, `OsgiJahiaFacts` is its implementation, and `FactsException` says that a source is unreadable. |
| `graphql` | The field `hardeningReport` of `admin.jahia` and its types. |
| `model` | The immutable results: `CheckResult`, `CheckOutcome`, `HardeningReport`, `Status` and `Severity`. |
| `probes` | `HardeningProbe`, the SAM probe of one check. |
| `service` | `HardeningReportService` registers the probes, while `ReportEngine` runs the checks and keeps the last report. `ReportSettings` and `HardeningReportConfig` hold the settings. |

The sources of the administration screen are in `src/javascript/`. The screen is a React
application that Vite builds as a federation remote of `app-shell`.

| Path | Role |
| -- | -- |
| `init.js` | The entry that `app-shell` loads. It loads the texts, then registers the screen. |
| `HardeningReport/` | `register.jsx` adds the administration route. `HardeningReportAdmin.jsx` is the screen with its two tabs, `Tabs.jsx` is the list of tabs, and `ReportPanel.jsx` is the Report tab. `reportModel.js` computes the global status and the counts. |
| `HardeningSettings/` | `HardeningSettings.jsx` is the Settings tab. `settingsModel.js` validates the form and builds the variables of the save, and `saveSettings.js` saves, then waits until the module applies the settings. |
| `ActionButton.jsx` | The button of the screen. A button that is not available keeps the keyboard focus. |
| `styles.module.css` | The styles of the screen. |
| `__mocks__/reactI18next.js` | The translation function of the unit tests. It reads `en.json`, and it throws on a key that does not exist. |

Other files:

- `src/main/resources/META-INF/configurations/` holds the default `.cfg` file.
- `src/main/resources/javascript/locales/` holds the texts of the screen, in English and in French.
- `src/main/resources/javascript/apps/` holds the build of the screen. Git ignores this folder.
- `vite.config.ts` configures the build and the unit tests of the screen.
- `src/test/java/` holds the unit tests. `FakeFacts` is the test double of `JahiaFacts`, and
  `MovingClock` is a clock that a test moves.
- `tests/` holds the end-to-end tests: Cypress, in a Docker stack.

## Add a check

1. Write the unit tests in `src/test/java/org/jahia/community/hardeningreport/checks/ChecksTest.java`,
   and see them fail.
2. When the check needs a new fact, add a method to `JahiaFacts`. Implement it in `OsgiJahiaFacts`,
   and add its value to `FakeFacts`.
3. Add a class in `checks/` that extends the package-private `AbstractHardeningCheck`. Give it an id
   of letters only, a severity and a description.
4. Register the class in `Checks.all`. The position in the list is the position in the report. The
   probe `Hardening<id>` then exists with no other change.
5. Add the check to the table in `README.md`, and update each count of checks. The screen needs
   no change: it shows the checks that the GraphQL report gives.
6. Add the id to `CHECK_IDS` in `tests/cypress/support/hardening.ts`. Keep the list sorted.

## Build and test

Build the module and run the unit tests with a JDK 11:

```bash
JAVA_HOME=<a JDK 11> mvn clean install
```

A SonarQube analysis needs a JDK 17 or later, because the scanner of the parent POM refuses Java 11.
The module still compiles to Java 11 bytecode:

```bash
JAVA_HOME=<a JDK 17> mvn clean install sonar:sonar
```

The build writes the coverage report in `target/site/jacoco/`. The target is a line coverage of 80 %
or more, and the module is at about 94 %.

Maven also builds the screen and runs its unit tests, with `frontend-maven-plugin`. The plugin
downloads Node.js and Yarn into `node/`, so the first build needs a network connection. Yarn 4 is
in `.yarn/releases/`, and `yarn install --immutable` fails when `yarn.lock` does not match
`package.json`.

The `.yarnrc.yml` of the root folder also applies in `tests/`. Keep the Yarn version of the root
`package.json` equal to the version of `tests/package.json`, which the test image installs. A later
Yarn rewrites `tests/yarn.lock` into a format that the test image refuses.

To work on the screen without Maven, use these commands:

```bash
yarn install
yarn test     # Vitest, with the coverage report in coverage/
yarn lint
yarn build    # writes src/main/resources/javascript/apps/
```

The coverage thresholds of `vite.config.ts` are 80 %, and the screen is at 100 % of the lines.

Run the end-to-end tests after a build of the module. They need Docker and a Jahia license:

```bash
cd tests
bash ci.build.sh
bash ci.startup.sh
```

[tests/README.md](tests/README.md) gives the requirements and the other ways to run the specs.

Lint the suite after a change of a `.ts` file:

```bash
cd tests
yarn install
yarn lint
```

## Invariants

A change must keep each of these rules.

- The checks change nothing on the Jahia that they check, because an administrator decides each
  fix. The one known side effect is in the MFA modules: `rootSecondFactors()` can make
  them write their record of `root` once. Add no other call that can write.
- The Java code has no GraphQL mutation and writes no configuration. The Settings tab saves the
  settings of the module with the `configuration` mutation of Jahia, on the PID of the module only.
  Add no write to another configuration.
- The two queries of the screen use the fetch policy `no-cache`. Both read the field
  `hardeningReport`, and in the Apollo cache each answer can remove the other one.
- The screen shows each text that comes from Jahia as text. Use no `dangerouslySetInnerHTML`, and
  put no value from Jahia into a translation that holds markup.
- The screen is usable with the keyboard only, and it meets WCAG 2.2 at level AAA where a tool can
  measure it. A status is never shown by its colour alone. Each new colour pair needs a contrast
  ratio of 7:1 or more for text.
- The administration route keeps its key `hardeningReport` and its registration priority 50.
  Another module can refer to the route by this key.
- `pom.xml` declares `app-shell=4.1.0` in `jahia-depends`. Without it, the module starts on an
  `app-shell` that cannot load a Vite remote, and the screen is absent with no error.
- A probe is never RED unless `maxHealth` is `RED`, and the default is `YELLOW`. A RED probe can make
  a load balancer take out every node, and a restart does not fix a finding.
- A probe never throws, because SAM shows a probe that throws as RED. `HardeningProbe` catches each
  `RuntimeException` and each `Error`, a fatal error of the JVM included. The probe then answers
  "Not checked", and its health is YELLOW at most.
- A check never passes when it could not read what it verifies, because a false PASS hides a risk:
  - UNKNOWN when this Jahia cannot tell;
  - ERROR when the check failed to run;
  - WARN when the data is truncated and shows no problem.
- One failed check never hides the others. `ReportEngine` turns its exception into an ERROR result.
  It does not catch a fatal error of the JVM. Such an error leaves the engine, and only
  `HardeningProbe` catches it: each probe then answers "Not checked".
- A report or a probe message holds only the class name of a failure, never an exception message. A
  message can hold a path or a query. The details go to the Jahia log.
- A report or a probe message never holds a configuration value that can be a secret, or the
  addresses of an address list. Each reader of the health check sees these messages.
- The module reads other modules by reflection through the OSGi service registry, with no dependency
  on their packages. An absent service or method gives an empty answer, and the check decides what it
  means. It reports UNKNOWN when it cannot tell.
- A value of the OSGi configuration that the module logs is sanitised, as `ReportSettings.forLog`
  does. A line break in a value must not start a new line in the log.
- The GraphQL operations stay under the single field `hardeningReport` of `admin.jahia`. A new root
  field can collide with the field of another module. The field also inherits the permission of
  `admin.jahia`.
- A report younger than one second is reused in every case. The checks read the repository under a
  lock that every probe waits for.
- The default `.cfg` file keeps its first line `# default configuration - won't be overridden`.
  Without it, a deployment overwrites the changes of the administrator.
- `pom.xml` has no `Import-Package` override and no property `jahia.modules.importPackage`. Each one
  can remove imports that the build finds.
- The jar manifests carry no local path, commit message or login, because the jars are public. The
  property `jahia.modules.bundle.removeheaders` and the `Built-By` entries of `pom.xml` do this.

## Conventions for tests

- The unit tests use JUnit 5, AssertJ and Mockito. Use `FakeFacts` to test a check.
- The unit tests of the screen use Vitest, Testing Library and axe-core. `vitest.setup.js` fails a
  test when an event handler throws, because React does not report such an error to the test.
- jsdom computes no layout, so the unit tests do not check the colour contrast. The Cypress spec
  of the screen runs axe in a browser for that.
- Each text of the screen has a key in `en.json` and in `fr.json`. `locales.test.js` compares the
  two files.
- Write the test first, and see it fail.
- Structure each test as Arrange, Act, Assert. Give it a name that describes the behaviour.
- In a Cypress spec that uses GraphQL, call `cy.apolloClient()` in `beforeEach` for the client of `root`.
- Test a refusal as a user that is not `root`.
- Use no fixed wait. Poll with `waitForReport` or `cy.waitUntil`.
- A helper yields `null` and never `undefined`. A Cypress callback that returns `undefined` yields
  the earlier subject.
- A spec restores what it changes, also when it fails.

## Conventions for the repository

- Sign each commit: `git commit -S -s`.
- Write the message as `<type>: <description>`. The types are `feat`, `fix`, `refactor`, `docs`,
  `test`, `chore`, `perf` and `ci`.
- A change reaches `main` through a pull request.
- A release tag has the form `X_X_X`.
- Write the documentation in plain technical English.

## Never commit

- `tests/.env`, which git ignores.
- The folders `tests/results/`, `tests/artifacts/` and `target/`.
- The folders `node/`, `node_modules/`, `coverage/` and `src/main/resources/javascript/apps/`.
- A license file, a password, a token or a key.
