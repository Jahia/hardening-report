# hardening-report

`hardening-report` is a Jahia module that checks the security configuration of a running Jahia.
It reports each check as a probe of
[Server Availability Manager](https://github.com/Jahia/server-availability-manager) (SAM), and it
gives all the checks together in a GraphQL report.

The module only reads. It never changes a setting, a node or a file.

A monitoring tool that already reads the SAM health check gets the hardening checks with no new
tool. Each check has a severity, a message that states what the check found, and a fix.

## Requirements

- Jahia 8.2.2.0 or later. The module was tested on Jahia 8.2.3.12 only.
- The modules `server-availability-manager` 3.0.0 or later and `graphql-dxm-provider`. Both are
  part of the Jahia distribution.
- Optional: the modules `jahia-sudo` and `mfa-factors-extensions`. The two checks of the root
  account read them, as [The root account](#the-root-account) describes.

## Installation

1. Build the module, as [Build](#build) describes.
2. In Jahia, go to **Administration → Server settings → System components → Modules**.
3. Upload `hardening-report-<version>.jar`, and check that the module is started.

The probes are available as soon as the module starts.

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
| `ContentSecurityPolicy` | MEDIUM | The check warns for each site that sends no enforced Content Security Policy. |
| `ApiTokenExpiry` | MEDIUM | The check warns when an active personal API token has no expiry date. |
| `SessionCookieHttpOnly` | MEDIUM | The check fails when the session cookie has no `HttpOnly` flag. |
| `SessionCookieSecure` | LOW | The check warns when the web application does not force the `Secure` flag of the session cookie. |
| `ClusterOnlyModules` | LOW | The check warns when `brute-force-login-protection` or `distributed-sessions` is installed but not started. |
| `RiskyModules` | MEDIUM | The check warns when a module of the `riskyModules` setting is started. |
| `KarafSshConsole` | LOW | The check warns when the Karaf SSH console listens on an interface other than loopback. |
| `RootDirectLogin` | LOW | The check warns when the root account can sign in directly. Only the module `jahia-sudo` can refuse this login. |
| `RootSecondFactor` | LOW | The check warns when the root account has set up no second factor that the MFA modules enforce. |

Some notes on the checks:

- `ContentSecurityPolicy` reads the policy of each site in the live workspace. It does not read
  the policy of a single page, which overrides the policy of its site.
- `ApiTokenExpiry` counts 1000 active tokens at most. When more tokens exist, the message gives
  the count as a lower bound.
- `ClusterOnlyModules` covers two modules that start only when cluster mode is on. When cluster
  mode is off, the message states it. The severity is LOW, because a standalone server with these
  modules installed is a known case.
- `GraphqlIntrospection` reports "Not checked" on a version of `graphql-dxm-provider` that has no
  introspection setting.

### The root account

The checks `RootDirectLogin` and `RootSecondFactor` read two community modules that are not part
of Jahia: `jahia-sudo` and `mfa-factors-extensions`. A stock Jahia lets `root` sign in directly,
with a password only. Both checks therefore warn when these modules are not installed.

- `RootDirectLogin` passes when `jahia-sudo` refuses the direct login of `root`. The check asks
  the running module for the state that applies now, because `jahia-sudo` ignores
  `rootLogin = deny` while no rule has `root` as its target. When `rootLogin.allowedIps` holds
  addresses, the message names this setting.
- `RootSecondFactor` passes when `root` has set up a factor that the setting `enforcedFactors` of
  the MFA modules lists. A factor that is not enforced does not count, because the core login of
  Jahia then accepts the password alone.
- `RootSecondFactor` warns when `loginGate.gateBasicAuth` is `false`, because a password in an
  HTTP Basic header then needs no second factor.
- `RootSecondFactor` also passes when `jahia-sudo` refuses the direct login of `root` from every
  address. The root account then needs no second factor.
- Both checks report "Not checked" on a version of these modules that does not give the state.
  The checks were tested with `jahia-sudo` 1.0.0 and `mfa-factors-extensions` 0.5.0.

`RootSecondFactor` asks the MFA modules for the factors of `root`. After an upgrade from the MFA
modules 0.4, the MFA modules can then copy the state of `root` to their own record tree. A login
of `root` starts the same copy.

### What Jahia cannot see

Three checks read a setting that a component in front of Jahia can replace. The message of each
of these checks states the limit, so that the probe gives no false alarm.

- **`SessionCookieSecure`**: Tomcat adds the `Secure` flag to each request that it sees as
  HTTPS. That includes a request that a reverse proxy forwards with `X-Forwarded-Proto: https`.
  The flag is missing only when the proxy does not send that header.
- **`ContentSecurityPolicy`**: a reverse proxy can add the policy header to the responses.
- **`KarafSshConsole`**: a firewall or a container network can block the port of the console.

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
| UNKNOWN | GREEN | The check could not read its input. The message starts with "Not checked". |

The message of a probe that is not GREEN ends with the fix, after the word `Fix:`.

**A failed check is YELLOW by default, not RED.** A RED probe makes `/modules/healthcheck` answer
an error status, 503 by default. A load balancer that reads this status can then take every node
out. A restart does not fix a configuration finding, so the nodes do not come back. Set
`maxHealth` to `RED` only when no load balancer reads the status of the health check.

The health check shows the probes of severity MEDIUM and above by default. To see the five LOW
checks too, call `/modules/healthcheck?severity=LOW`.

The module computes the checks once, then reuses the report for the cache duration. One health
check therefore runs the checks once at most.

## The GraphQL report

The field `admin.jahia.hardeningReport` gives every check with its true status. The `maxHealth`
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
      }
    }
  }
}
```

Set `refresh` to `true` to run the checks at once and not reuse the last report.

The report describes the node that answers. In a cluster, each node computes its own report.

## Configuration

The settings are in the OSGi configuration `org.jahia.community.hardeningreport`. The module
ships the file `org.jahia.community.hardeningreport.cfg` in `karaf/etc`, and Jahia keeps the
changes that you make in it.

| Setting | Default | Meaning |
|---|---|---|
| `cacheTtl` | `300` | The seconds that the probes and the GraphQL report reuse a report. |
| `maxHealth` | `YELLOW` | The highest health that a probe reports: `GREEN`, `YELLOW` or `RED`. |
| `riskyModules` | `extended-groovy-console,osgi-configurations-manager` | The modules that the `RiskyModules` check looks for, as symbolic names. |
| `disabledChecks` | empty | The checks to leave out, as check ids. A disabled check has no probe. |

An invalid value takes its default, and the Jahia log reports it.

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

Build with a JDK 11:

```bash
JAVA_HOME=/usr/lib/jvm/java-11-openjdk-amd64 mvn clean package
```

The build runs the unit tests and writes `target/hardening-report-<version>.jar`.

## End-to-end tests

The folder `tests/` holds a Cypress suite that runs the module on a real Jahia in Docker. The suite
covers these subjects:

- the probes in the health check,
- the GraphQL report as `root`, as a guest and as an editor of a site,
- the settings of the module,
- the two checks of the root account, against `jahia-sudo` 1.0.0 and the MFA modules 0.5.0.

```bash
cd tests
bash ci.build.sh
bash ci.startup.sh
```

The suite needs Docker and a Jahia license. [tests/README.md](tests/README.md) gives the
requirements, the specs and the other ways to run them.

## License

MIT. See [LICENSE.txt](LICENSE.txt).
