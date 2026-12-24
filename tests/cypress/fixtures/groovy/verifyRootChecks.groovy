// verifyRootChecks.groovy: reads RootDirectLogin and RootSecondFactor against the real modules
// jahia-sudo and mfa-factors-extensions. It changes two settings of these modules for a few
// seconds, reads the two checks, and puts the settings back. Run it on a test Jahia only: while
// it runs, the direct login of root is refused, then a login with a password only is refused.
// It throws when a reading is wrong, and each reading is logged on its own line with the prefix HRD|.
//
// Recovery: when the Jahia stops between a change and its restore, a setting stays and root is refused.
// Throw the test container away, or edit two files in karaf/etc of the Jahia, then start the Jahia:
// - in the .cfg file of the PID org.jahia.community.sudo, remove the line "rootLogin = deny";
// - in the .cfg file of the PID org.jahia.modules.mfa.extensions, remove the line "enforcedFactors".
import org.jahia.osgi.BundleUtils
import org.slf4j.LoggerFactory

def SUDO = "org.jahia.community.sudo"
def MFA = "org.jahia.modules.mfa.extensions"
def DIRECT = "RootDirectLogin"
def FACTOR = "RootSecondFactor"
def WAIT_MS = 30000

def log = LoggerFactory.getLogger("verify-root-checks")
def service = BundleUtils.getOsgiService("org.jahia.community.hardeningreport.service.HardeningReportService", null)
def configAdmin = BundleUtils.getOsgiService("org.osgi.service.cm.ConfigurationAdmin", null)
if (service == null || configAdmin == null) {
    throw new IllegalStateException("verify-root-checks: hardening-report is not started")
}
def failures = []

// Reads a check until it has the wanted status and message, because a module applies a new setting
// a moment after the change.
def expect = { String step, String id, String status, String text ->
    def result = null
    def end = System.currentTimeMillis() + WAIT_MS
    while (true) {
        result = service.getReport(true).find(id).get().result
        def found = result.status.toString() == status && result.message.contains(text)
        if (found || System.currentTimeMillis() > end) {
            log.info("HRD| ${step} | ${id} | ${result.status} | ${result.message}")
            if (!found) {
                failures << "${step}: ${id} is ${result.status}, expected ${status} with '${text}'"
            }
            return
        }
        Thread.sleep(500)
    }
}

// Changes keys of a configuration and returns its earlier properties.
def change = { String pid, Map values ->
    def configuration = configAdmin.getConfiguration(pid, null)
    def before = configuration.properties ?: new Hashtable()
    def after = new Hashtable()
    Collections.list(before.keys()).each { after.put(it, before.get(it)) }
    values.each { key, value -> after.put(key, value) }
    configuration.update(after)
    return before
}
def restore = { String pid, before -> configAdmin.getConfiguration(pid, null).update(before) }

expect("defaults", DIRECT, "WARN", "can sign in directly.")
expect("defaults", FACTOR, "WARN", "no second factor is enforced")

def sudoBefore = change(SUDO, ["rule.lab.groups": "administrators", "rootLogin": "deny"])
try {
    expect("deny", DIRECT, "PASS", "refuses the direct login of root.")
    expect("deny", FACTOR, "PASS", "cannot sign in directly")
} finally {
    restore(SUDO, sudoBefore)
}
expect("restored", DIRECT, "WARN", "can sign in directly.")

def mfaBefore = change(MFA, ["enforcedFactors": "totp"])
try {
    expect("enforced", FACTOR, "WARN", "none of the enforced")
} finally {
    restore(MFA, mfaBefore)
}
expect("restored", FACTOR, "WARN", "no second factor is enforced")

if (failures) {
    throw new IllegalStateException("verify-root-checks: " + failures.join("; "))
}
