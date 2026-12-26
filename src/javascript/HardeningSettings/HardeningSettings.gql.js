import {gql} from '@apollo/client';

// The field settings does not run the checks.
export const GET_SETTINGS = gql`
    query HardeningReportSettings {
        admin {
            jahia {
                hardeningReport {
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
`;

// The configuration mutation of Jahia stores the four values in one write. With updateOnly, it
// answers no configuration, and writes nothing, when the configuration file does not exist.
export const SAVE_SETTINGS = gql`
    mutation HardeningReportSaveSettings(
        $pid: String!
        $cacheTtl: String!
        $maxHealth: String!
        $riskyModules: String!
        $disabledChecks: String!
    ) {
        admin {
            jahia {
                configuration(pid: $pid, updateOnly: true) {
                    cacheTtl: value(name: "cacheTtl", value: $cacheTtl)
                    maxHealth: value(name: "maxHealth", value: $maxHealth)
                    riskyModules: value(name: "riskyModules", value: $riskyModules)
                    disabledChecks: value(name: "disabledChecks", value: $disabledChecks)
                }
            }
        }
    }
`;

/** @returns the settings of the answer of GET_SETTINGS, undefined when the answer holds none */
export const readSettings = data => data?.admin?.jahia?.hardeningReport?.settings;
