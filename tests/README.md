# End-to-end tests

The suite runs the module on a real Jahia with Cypress and the `@jahia/cypress` harness. Docker
starts the Jahia and the tests.

## What the suite covers

| Spec | What the spec checks |
|---|---|
| `01-healthCheck.cy.ts` | The health check of Server Availability Manager holds one probe for each check. No probe is RED with the default settings. |
| `02-graphqlReport.cy.ts` | The GraphQL report lists each check. A guest and an editor of a site cannot read the report. |
| `03-settings.cy.ts` | The settings `disabledChecks`, `riskyModules` and `maxHealth` change the report and the probes. |
| `04-rootChecks.cy.ts` | The two checks of the root account follow the settings of `jahia-sudo` and of the MFA modules. |

The provisioning file `assets/provisioning.yml` installs the Digitall demo site, `jahia-sudo` 1.0.0
and the MFA modules 0.5.0. The Jahia of the suite runs in production mode, which `docker-compose.yml`
sets.

`03-settings.cy.ts` and `04-rootChecks.cy.ts` change settings of the Jahia for a few seconds and
put them back. Run the suite on a test Jahia only.

## Requirements

- Docker with Docker Compose, Node.js 22 and Yarn 4.
- A Jahia license. The start script reads it from the variable `JAHIA_LICENSE`, as base64 text, or
  from the file `/tmp/license.xml`.
- The ports 8080 and 8000 are free.

## Run the suite in Docker

Build the module first, because the suite deploys `../target/*-SNAPSHOT.jar`.

```bash
bash ci.build.sh      # builds the test image and copies the module to ./artifacts
bash ci.startup.sh    # starts Jahia, provisions it, runs the specs
```

`ci.startup.sh` ends with the status of the suite. Run `ci.build.sh` again after each change below
`tests/`, or the test image keeps the earlier files.

The reports stay in the test container. Copy them, then remove the containers:

```bash
docker cp cypress:/home/jahians/results ./results
docker compose down
```

The containers are named `jahia` and `cypress`, as in the other Jahia modules, and Docker Compose
names the project `tests` after the folder. Do not start the suite while the suite of another module runs on the
same machine. The second start replaces the containers of the first one.

## Run the specs from this machine

Use this method to write or debug a spec. Jahia runs in Docker, and Cypress runs on this machine.

```bash
yarn install
bash ci.startup.sh notests                 # starts Jahia only
source set-env.sh                          # needed in each new terminal
export JAHIA_URL=http://localhost:8080     # needed in each new terminal
bash env.run.sh                            # provisions Jahia and runs the suite once
yarn e2e:debug                             # opens the Cypress runner
```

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
