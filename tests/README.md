# End-to-end tests

The suite runs the module on a real Jahia with Cypress and the `@jahia/cypress` harness. Docker
starts the Jahia and the tests.

## What the suite covers

| Spec | What the spec checks |
|---|---|
| `01-healthCheck.cy.ts` | The health check of Server Availability Manager holds one probe for each check. No probe is RED with the default settings. |
| `02-graphqlReport.cy.ts` | The GraphQL report lists each check, and no check has the status ERROR. The `settings` field gives the applied settings and does not run the checks. A guest and an editor of a site cannot read the report. |
| `03-settings.cy.ts` | The settings `disabledChecks`, `riskyModules` and `maxHealth` change the report and the probes. |
| `04-rootChecks.cy.ts` | The two checks of the root account follow the settings of `jahia-sudo` and of the MFA modules. |
| `05-apiTokens.cy.ts` | The `ApiTokenExpiry` check finds and counts an active personal API token of `root` that has no expiry date. |
| `06-adminScreen.cy.ts` | The administration screen, in a browser. The Report tab shows the checks of the GraphQL report and runs them on request. The Settings tab shows the settings and saves them. Both tabs meet the rules that axe checks for WCAG 2.2, level AAA included. The screen is never wider than the page. An editor of a site does not get the screen. |

The provisioning file `assets/provisioning.yml` installs `app-shell` 4.1.0, the Digitall demo site,
`jahia-sudo` 1.0.0 and the MFA modules 0.5.0. The Jahia of the suite runs in production mode, which `docker-compose.yml`
sets.

`03-settings.cy.ts`, `04-rootChecks.cy.ts` and `06-adminScreen.cy.ts` change settings of the Jahia
for a few seconds and put them back. `06-adminScreen.cy.ts` writes screenshots of the screen in
`results/screenshots/`. `05-apiTokens.cy.ts` creates a token of `root` with the name
`hardening-report-e2e-no-expiry`, and deletes it. Run the suite on a test Jahia only.

`05-apiTokens.cy.ts` needs a Jahia where no other active token is without an expiry date, as on a
new Jahia.

`04-rootChecks.cy.ts` refuses the login of `root` while it runs. When the Jahia stops before the
spec puts the settings back, `root` stays refused. Remove the containers then, or follow the
recovery steps at the top of `cypress/fixtures/groovy/verifyRootChecks.groovy`.

## Requirements

- Docker with Docker Compose, Node.js 22 and Yarn 4. The harness calls the `docker-compose` command.
- `jq` and `curl`, to run the specs from this machine.
- A Jahia license. The start script reads it from the variable `JAHIA_LICENSE`, as base64 text, or
  from the file `/tmp/license.xml`.
- The port 8080 is free. Docker publishes Jahia on `127.0.0.1` only, so another machine cannot
  reach the test Jahia.

## Run the suite in Docker

Build the module first, because the suite deploys `../target/*-SNAPSHOT.jar`.

```bash
bash ci.build.sh      # builds the test image and copies the module to ./artifacts
bash ci.startup.sh    # starts Jahia, provisions it, runs the specs
```

`ci.startup.sh` ends with the status of the suite. Run `ci.build.sh` again after each change below
`tests/`, or the test image keeps the earlier files.

The reports stay in the test container. Remove the `results` folder of an earlier run, copy the
reports, then remove the containers:

```bash
rm -r ./results       # skip this line when there is no ./results folder
docker cp cypress:/home/jahians/results ./results
source set-env.sh     # docker compose reads the image names from these variables
docker compose down
```

Without the first command, the reports of the earlier run stay in the folder with the new ones.

The containers are named `jahia` and `cypress`, as in the other Jahia modules. `docker-compose.yml`
names the Docker Compose project `hardening-report`. Do not start the suite while the suite of
another module runs on the same machine. Docker then refuses the second start, because the
container names are in use. The first suite goes on.

Do not set the `COMPOSE_PROJECT_NAME` variable to the project name of another suite. A start then
replaces the containers of that suite.

## Run the specs from this machine

Use this method to write or debug a spec. Jahia runs in Docker, and Cypress runs on this machine.

```bash
yarn install
source set-env.sh                          # needed in each new terminal
npx --yes --package @jahia/cypress@7.4.0 ci.startup notests   # starts Jahia only
export JAHIA_URL=http://localhost:8080     # needed in each new terminal
bash env.run.sh                            # provisions Jahia and runs the suite once
yarn e2e:debug                             # opens the Cypress runner
```

`ci.startup.sh` does not pass its arguments to the harness. To start Jahia only, call the harness
directly, as above. Use the `@jahia/cypress` version that `package.json` names.

`set-env.sh` does not set `JAHIA_URL`, because the test container reads the same file and needs
the address `http://jahia:8080` that `docker-compose.yml` gives to it.

## Settings

`set-env.sh` reads the settings from `.env`, or from `.env.example` when there is no `.env`. Git
ignores `.env`, so a license or a password can go there. Write no comment and no empty line in
these two files, because `set-env.sh` exports each line.

The test image holds a copy of both files, with two effects:

- Do not set `JAHIA_URL` in them. A value there replaces the address of the Jahia container.
- Do not publish the test image when `.env` holds a license or a password.

| Variable | Meaning |
|---|---|
| `JAHIA_IMAGE` | The Docker image of the Jahia under test. |
| `TESTS_IMAGE` | The name of the test image that `ci.build.sh` builds. |
| `MANIFEST` | The provisioning file that the tests apply before the specs. |
| `MODULE_ID` | The module whose presence the run checks before the specs. |
| `SUPER_USER_PASSWORD` | The password that the test Jahia gives to `root`. |
| `YARN_VERSION` | The version of Yarn in the test image. It must match `packageManager` in `package.json`. |
