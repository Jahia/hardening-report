# hardening-report

`hardening-report` is a Jahia module that checks the security configuration of a running Jahia.
It reports each check as a probe of
[Server Availability Manager](https://github.com/Jahia/server-availability-manager) (SAM). It also
gives all the checks together in a GraphQL report and in a screen of the Jahia administration.

The checks write nothing: they change no setting, no node and no file. The module changes one thing
only, and only on request: its own settings, when an administrator saves them in
[the administration screen](#the-administration-screen). One check has a side
effect in other modules. The `RootSecondFactor` check calls the MFA modules, and they can then
write their own record of `root` once. [The root account](#the-root-account) gives the details.

A monitoring tool that already reads the SAM health check gets the hardening checks with no new
tool. Each check has a severity, a message that states what the check found, and a fix.

## Requirements

- Jahia 8.2.2.0 or later. The module was tested on Jahia 8.2.3.12 only.
- The modules `server-availability-manager` 3.0.0 or later and `graphql-dxm-provider`. Both are
  part of the Jahia distribution.
- The module `app-shell` 4.1.0 or later, which loads the administration screen. The module
  declares this dependency, so Jahia does not start the module with an earlier `app-shell`.
  `app-shell` 4.1.0 needs Jahia 8.2.2.0 or later.
- Optional: the modules `jahia-sudo` and `mfa-factors-extensions`. The two checks of the root
  account read them, as [The root account](#the-root-account) describes.

## Installation

1. Build the module, as [Build](#build) describes.
2. In Jahia, go to **Administration → Server settings → System components → Modules**.
3. Upload `hardening-report-<version>.jar`, and check that the module is started.

The probes are available as soon as the module starts. The screen is in
**Administration → Server → Configuration → Hardening report**.

## The checks

The module runs fourteen checks. The probe of a check has the name `Hardening` followed by the id
of the check, for example `HardeningOperatingMode`.

| Check id | Severity | What the check reports |
|---|---|---|
| `OperatingMode` | HIGH | The check fails when `operatingMode` is `development`. |
| `ApiSecurityProfile` | HIGH | The check fails when `security.profile` is `open`. It warns for `compat`, for `off` and for `security.legacyMode=true`. |
| `CorsOrigins` | HIGH | The check fails when `cors.allowed.origins` of the API security filter allows every origin with `*`. |
| `CsrfGuard` | HIGH | The check fails when `jahia-csrf-guard` is not started or is switched off. It warns when the protection against cross-site write requests is off. |
| `GraphqlIntrospection` | MEDIUM | The check fails when GraphQL introspection needs no permission. |
| `ContentSecurityPolicy` | MEDIUM | The check warns when a site sends no enforced Content Security Policy, or when the module `content-security-policy` is not started. |
| `ApiTokenExpiry` | MEDIUM | The check warns when an active personal API token has no expiry date. |
| `SessionCookieHttpOnly` | MEDIUM | The check fails when the session cookie has no `HttpOnly` flag. |
| `SessionCookieSecure` | LOW | The check warns when the web application does not force the `Secure` flag of the session cookie. |
| `ClusterOnlyModules` | LOW | The check warns when `brute-force-login-protection` or `distributed-sessions` is installed but not started. |
| `RiskyModules` | MEDIUM | The check warns when a module of the `riskyModules` setting is started. |
| `KarafSshConsole` | LOW | The check warns when the Karaf SSH console listens on an interface other than loopback. |
| `RootDirectLogin` | LOW | The check warns when the root account can sign in directly. Only the module `jahia-sudo` can refuse this login. |
| `RootSecondFactor` | LOW | The check warns when the root account has set up no second factor that the MFA modules enforce. |

Some notes on the checks:

- `ContentSecurityPolicy` reads the policy of each site in the live workspace, except the system
  site. It does not read the policy of a single page, which overrides the policy of its site. The
  message names 10 sites at most, and counts the others.
- `CsrfGuard` reads each switch as CSRF Guard does. A switch is on only when its key is absent or
  its value is `true`. A value such as `off`, `no` or `0` switches the protection off, and the
  check reports it. An empty value switches the two settings of `jahia-csrf-guard` off. The OWASP
  library reads an empty `org.owasp.csrfguard.Enabled` as on.
- `ApiTokenExpiry` searches only the active tokens that have no expiry date, and reads 1000 of
  them at most. When more exist, the message gives the count as a lower bound. When the check finds
  no such token but did not read every token, it warns. It passes when the module
  `personal-api-tokens` is not started.
- `ClusterOnlyModules` covers two modules that start only when cluster mode is on. When cluster
  mode is off, the message states it. The severity is LOW, because a standalone server with these
  modules installed is a known case.
- `GraphqlIntrospection` reports "Not checked" on a version of `graphql-dxm-provider` that has no
  introspection setting.
- `KarafSshConsole` reports "Not checked" when the configuration of the console gives no `sshHost`.

### The root account

The checks `RootDirectLogin` and `RootSecondFactor` read two community modules that are not part
of Jahia: `jahia-sudo` and `mfa-factors-extensions`. A stock Jahia lets `root` sign in directly,
with a password only. Both checks therefore warn when these modules are not installed.

- `RootDirectLogin` passes when `jahia-sudo` refuses the direct login of `root`. The check asks
  the running module for the state that applies now, because `jahia-sudo` ignores
  `rootLogin = deny` while no rule has `root` as its target. When `rootLogin.allowedIps` holds
  addresses, the message names this setting.
- `RootDirectLogin` warns when an entry of `rootLogin.allowedIps` is a block with the prefix `/0`.
  Such a block covers every address, so `root` can sign in directly from everywhere.
- `RootDirectLogin` also warns when a block has a very short prefix: shorter than `/8` for IPv4, or
  shorter than `/16` for IPv6. Such a block covers a very large range of addresses, and two blocks
  with the prefix `/1` cover every address.
- `RootDirectLogin` warns when `rootLogin.allowedIps` holds addresses and `jahia-sudo` reads the
  client address from a header. `jahia-sudo` does so when `rootLogin.clientIpHeader` names a header,
  or when `rootLogin.trustContainerAddress` is `true`. A client can then send the header with a
  listed address. Use these two settings only behind a reverse proxy that overwrites the header.
- `RootSecondFactor` passes when `root` has set up a factor that the setting `enforcedFactors` of
  the MFA modules lists. A factor that is not enforced does not count, because the core login of
  Jahia then accepts the password alone.
- `RootSecondFactor` ignores the letter case when it compares the factor types of `root` with
  `enforcedFactors`, as the MFA modules do. A factor of type `WebAuthn` therefore counts when
  `enforcedFactors` lists `webauthn`. The message and the fix of the check give each factor type in
  lower case.
- `RootSecondFactor` warns when `loginGate.gateBasicAuth` is `false`, because a password in an
  HTTP Basic header then needs no second factor.
- `RootSecondFactor` names `loginGate.ipWhitelist` when this setting holds addresses. A client
  from one of these addresses signs in with a password only.
- `RootSecondFactor` warns when an entry of `loginGate.ipWhitelist` is a block with the prefix
  `/0`, because no client then needs a second factor. The check also warns for a very short prefix,
  with the same two limits as `RootDirectLogin`.
- Both checks read the prefix of a block as a number, so `/00` and `/+0` count as `/0`.
- `RootSecondFactor` warns when `loginGate.ipWhitelist` holds addresses and
  `loginGate.trustForwardedFor` is `true`. A client can then send the `X-Forwarded-For` header with
  a listed address. Use this setting only behind a reverse proxy that overwrites the header.
- `RootSecondFactor` also passes when `jahia-sudo` refuses the direct login of `root` from every
  address. The root account then needs no second factor.
- `RootDirectLogin` reports "Not checked" on a version of `jahia-sudo` that does not give the
  state. `RootSecondFactor` reports "Not checked" on a version of the MFA modules that does not
  give the factors of `root`.
- The checks were tested with `jahia-sudo` 1.0.0 and `mfa-factors-extensions` 0.5.0.

`RootSecondFactor` asks the MFA modules for the factors of `root`. After an upgrade from the MFA
modules 0.4, the MFA modules can then copy the state of `root` to their own record tree. They do
it once, and a login of `root` starts the same copy. No other check has such an effect. To prevent
it, list `RootSecondFactor` in `disabledChecks`.

### What Jahia cannot see

Three checks read a setting that a component in front of Jahia can replace. The message of each
of these checks states the limit, so that the probe gives no false alarm.

- **`SessionCookieSecure`**: Tomcat adds the `Secure` flag to each request that it sees as
  HTTPS. That includes a request that a reverse proxy forwards with `X-Forwarded-Proto: https`.
  The flag is missing only when the proxy does not send that header.
- **`ContentSecurityPolicy`**: a reverse proxy can add the policy header to the responses.
- **`KarafSshConsole`**: a firewall or a container network can block the port of the console.

### The stored value and the live value of a setting

A check that reads an OSGi configuration reads the stored value of a setting. The check does not
read the live value, which is the value that the module that owns the setting uses. The two values
can differ, because a module can keep an earlier value after you remove a setting from its
configuration.

- To change a security setting, write the new value in the configuration. Do not only remove the
  line of the setting.
- After you remove a security setting, restart the module that owns the setting, or restart Jahia.
  Then read the report again.

### A stock Jahia 8.2.3.12

On a new Jahia 8.2.3.12 in production mode, ten checks pass and four checks warn:
`SessionCookieSecure`, `KarafSshConsole`, `RootDirectLogin` and `RootSecondFactor`. The four
checks have the severity LOW, which is below the default threshold of the health check. The
health check therefore stays GREEN.

## The probes

Each enabled check is a probe of SAM. The health of a probe follows the status of its check:

| Status of the check | Health of the probe | Meaning |
|---|---|---|
| PASS | GREEN | The setting is correct. |
| WARN | YELLOW | The setting is weak, or Jahia cannot see the whole configuration. |
| FAIL | YELLOW by default, RED when `maxHealth` is `RED` | The setting is unsafe. |
| UNKNOWN | GREEN | This Jahia cannot tell, for example because a module has no such setting in its version. The message starts with "Not checked". |
| ERROR | YELLOW, never RED | The check failed to run. The message names the class of the root cause, and the Jahia log gives the details. |

The message of a probe that is not GREEN ends with the fix, after the word `Fix:`.

An ERROR is not an UNKNOWN. A check that fails to run sees nothing, so its probe is YELLOW until a
person reads the Jahia log. When `maxHealth` is `GREEN`, this probe stays GREEN like the others.

When the module cannot build the report at all, the message of each probe starts with
"Not checked". Each probe is then YELLOW, or GREEN when `maxHealth` is `GREEN`. A fatal error of the
JVM in one check has this effect, for example a `StackOverflowError` in a module that the check
calls. The message of each probe then names the class of the error, and the Jahia log gives the
details. A hardening probe never makes the health check fail because of an error in a check.

**A failed check is YELLOW by default, not RED.** A RED probe makes `/modules/healthcheck` answer
an error status, 503 by default. A load balancer that reads this status can then take every node
out. A restart does not fix a configuration finding, so the nodes do not come back. Set
`maxHealth` to `RED` only when no load balancer reads the status of the health check.

The health check shows the probes of severity MEDIUM and above by default. To see the five LOW
checks too, call `/modules/healthcheck?severity=LOW`.

The module computes the checks once, then reuses the report for the cache duration. The module
also reuses a report that is less than one second old in every case, even when `cacheTtl` is `0`.
The probes of one health check therefore normally read the same report.

The messages of the probes describe the configuration of the server. They hold site keys, the
host and the port of the SSH console, and the started risky modules. The messages also name the
installed cluster modules that are not started, and give the count of tokens without expiry date.

The `RootSecondFactor` messages say whether `root` has a second factor. They name the enforced
factor types, and which of them `root` set up. The messages of the two checks of the root account
also say whether an address list makes an exception. They say how the modules read the client
address, and they never hold the addresses.

Each person and each tool that can read the SAM health check can read these messages. A monitoring
tool also stores them, and can forward them to other systems, such as an alert channel. Protect
the access to the health check and to the monitoring data as you protect the administration of
Jahia.

## The GraphQL report

The field `admin.jahia.hardeningReport` gives every enabled check with its true status. The `maxHealth`
setting does not change this report. The field requires the same permission as the other fields
under `admin.jahia`, and a guest gets "Permission denied".

```graphql
query {
  admin {
    jahia {
      hardeningReport(refresh: false) {
        checkedAt
        checks {
          id
          probe
          severity
          status
          description
          message
          remediation
        }
        settings {
          cacheTtl
          maxHealth
          riskyModules
          disabledChecks
          unknownCheckIds
          checks {
            id
            severity
            description
            enabled
          }
        }
      }
    }
  }
}
```

The `status` of a check is `PASS`, `WARN`, `FAIL`, `UNKNOWN` or `ERROR`, as
[The probes](#the-probes) describes. The `remediation` field holds the fix of a `WARN` or a `FAIL`.
For an `ERROR`, the field says where to find the cause. For the other statuses, the field is empty.

Set `refresh` to `true` to run the checks again and not reuse the last report. The module still
reuses a report that is less than one second old, so many requests cannot run the checks without
a pause. A change of the settings of the module always gives a new report at once.

The `settings` field gives the settings that the module applies, after it replaced each invalid
value with its default. `cacheTtl` is in seconds. `unknownCheckIds` holds the values of
`disabledChecks` that are not check ids. `settings.checks` lists every check of the module, also a
disabled one, with its `enabled` state. A query that asks for `settings` only does not run the
checks.

The report describes the node that answers. In a cluster, each node computes its own report.

## The administration screen

The screen is in **Administration → Server → Configuration → Hardening report**, at the address
`/jahia/administration/hardeningReport`. Its entry needs the `admin` permission, and its data come
from the field `admin.jahia.hardeningReport`. The screen has an English text and a French text. The
module gives the description, the message and the fix of a check in English only.

The screen has two tabs:

- **Report** shows the global status, the number of checks for each status, and the time of the
  report. A table gives one row for each check: its id, its severity, its status, what the check
  saw, and the fix. The global status is the worst status of the checks, in this order: `FAIL`,
  `WARN`, `ERROR`, `UNKNOWN`, `PASS`. The button **Run the checks now** asks for a new report, as
  `refresh: true` does.
- **Settings** shows the four settings of [Configuration](#configuration) and saves new values.
  Each check has a check box, and a check box that is not selected puts the check in
  `disabledChecks`.

The Settings tab saves with the `configuration` mutation that Jahia gives under `admin.jahia`. The
module adds no mutation of its own. Jahia writes the four values to the OSGi configuration of the
module in one step, and the module then reads the new settings. In the `.cfg` file, Jahia replaces
the four values and keeps the comments.

After a save, the screen reads the settings again until the module applies them, and the Report
tab reads a new report. When the module does not apply the values in about 10 seconds, the screen
says so. The values are then stored, and the button **Read the settings again** shows when the
module applies them.

The screen shows the node that answers, like the GraphQL report. In a cluster, check each node.

## Configuration

The settings are in the OSGi configuration `org.jahia.community.hardeningreport`. The module
ships the file `org.jahia.community.hardeningreport.cfg` in `karaf/etc`, and Jahia keeps the
changes that you make in it. Change the settings in that file, or in the Settings tab of
[the administration screen](#the-administration-screen).

| Setting | Default | Meaning |
|---|---|---|
| `cacheTtl` | `300` | The seconds that the probes and the GraphQL report reuse a report. The module reuses a report for one second at least, also when the value is `0`. |
| `maxHealth` | `YELLOW` | The highest health that a probe reports: `GREEN`, `YELLOW` or `RED`. |
| `riskyModules` | `extended-groovy-console,osgi-configurations-manager` | The modules that the `RiskyModules` check looks for, as symbolic names. |
| `disabledChecks` | empty | The checks to leave out, as check ids. A disabled check has no probe. |

The Jahia log reports a wrong value once each time the module reads the settings: at its start and
after each change.

- An invalid `cacheTtl` or `maxHealth` takes its default, and the log names the setting.
- An id of `disabledChecks` that is not a check id disables nothing, and the log names the id. A
  check id has the exact case of the table in [The checks](#the-checks). The log cuts a long id, and
  it shows `?` in place of each control character.
- The log reports nothing about `riskyModules`. The module cannot verify a module name, so a name
  with a typing error matches no module.

The SAM configuration still sets the severity of each probe, with the key
`probes.<probe name>.severity` of `org.jahia.modules.sam.healthcheck.ProbesRegistry.cfg`.

## What the module does not check

The module leaves these items out on purpose:

- **Module versions and security advisories.** The module `security-updates` covers them.
- **HSTS and the other response headers.** Jahia does not send HSTS. A reverse proxy or a load
  balancer normally adds it, and Jahia cannot see that component.
- **The `SameSite` attribute of the session cookie.** Tomcat sets it in `context.xml`, and the
  module has no reliable way to read that file.
- **Access to the tools area from the internet.** Jahia protects `/tools` and `/modules/tools`
  with a login and the `systemToolsAccess` permission. Only the reverse proxy can block these
  paths from outside, and Jahia cannot see its rules.
- **The provisioning API.** Jahia 8.2.3.12 answers 401 to a guest on `/modules/api/provisioning`.
  No setting was found that opens it.
- **The name of the `root` account.** No supported way to rename the account was found, so a
  check would have no fix to give.

## Build

Build the module and run the unit tests with a JDK 11:

```bash
JAVA_HOME=<a JDK 11> mvn clean package
```

The build writes `target/hardening-report-<version>.jar`.

Maven also builds the administration screen with [Vite](https://vite.dev/) and runs its unit tests.
For that step, the build downloads Node.js 22 and Yarn into the folder `node/`. It downloads the
JavaScript dependencies into `node_modules/`. The first build therefore needs a network connection.

A SonarQube analysis needs a JDK 17 or later, because the scanner of the parent POM refuses Java 11.
The module still compiles to Java 11 bytecode:

```bash
JAVA_HOME=<a JDK 17> mvn clean install sonar:sonar
```

[AGENTS.md](AGENTS.md) gives the layout of the code and the rules that a change must keep.

## End-to-end tests

The folder `tests/` holds a Cypress suite that runs the module on a real Jahia in Docker. The suite
covers these subjects:

- the probes in the health check,
- the GraphQL report as `root`, as a guest and as an editor of a site,
- the settings of the module,
- the administration screen in a browser: the report, the settings, a save, and the accessibility
  rules that axe checks,
- the two checks of the root account, against `jahia-sudo` 1.0.0 and the MFA modules 0.5.0,
- the `ApiTokenExpiry` check, with a real token of the module `personal-api-tokens`.

Build the module first, then run the suite:

```bash
cd tests
bash ci.build.sh
bash ci.startup.sh
```

The suite needs Docker and a Jahia license. [tests/README.md](tests/README.md) gives the
requirements, the specs and the other ways to run them.

## Security

[SECURITY.md](SECURITY.md) says where to find the information to report a vulnerability.

## License

MIT. See [LICENSE.txt](LICENSE.txt).
