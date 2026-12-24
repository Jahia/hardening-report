package org.jahia.community.hardeningreport.model;

/**
 * The outcome of one check.
 *
 * <ul>
 *   <li>PASS: the setting is correct.</li>
 *   <li>UNKNOWN: this Jahia cannot tell, for example because a module has no such setting in this version.</li>
 *   <li>ERROR: the check failed to run. Its result is not known, and the Jahia log gives the cause.</li>
 *   <li>WARN: the setting is weak, or Jahia cannot see the whole configuration.</li>
 *   <li>FAIL: the setting is unsafe.</li>
 * </ul>
 */
public enum Status {
    PASS, UNKNOWN, ERROR, WARN, FAIL
}
