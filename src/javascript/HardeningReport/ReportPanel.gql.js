import {gql} from '@apollo/client';

// With refresh, the module runs the checks now. A report less than one second old is reused in every case.
export const GET_REPORT = gql`
    query HardeningReport($refresh: Boolean) {
        admin {
            jahia {
                hardeningReport(refresh: $refresh) {
                    checkedAt
                    checks {
                        id
                        severity
                        status
                        description
                        message
                        remediation
                    }
                    settings {
                        checks {
                            id
                            enabled
                        }
                    }
                }
            }
        }
    }
`;

/** @returns the report of the answer of GET_REPORT, undefined when the answer holds none */
export const readReport = data => {
    const report = data?.admin?.jahia?.hardeningReport;
    return report && Array.isArray(report.checks) ? report : undefined;
};
