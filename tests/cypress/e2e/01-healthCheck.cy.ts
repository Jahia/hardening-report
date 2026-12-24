import {Probe, PROBE_NAMES, readProbes} from '../support/hardening';

describe('Hardening probes in the health check', () => {
    const names = (probes: Probe[]): string[] => probes.map(probe => probe.name).sort();
    const find = (probes: Probe[], name: string): Probe => {
        const probe = probes.filter(p => p.name === name)[0];
        expect(probe, `the probe ${name}`).to.be.an('object');
        return probe;
    };

    beforeEach(() => {
        cy.apolloClient();
    });

    it('registers one probe for each check', () => {
        readProbes('LOW').then(probes => {
            expect(names(probes)).to.deep.equal(PROBE_NAMES);
        });
    });

    it('shows no RED probe with the default settings', () => {
        readProbes('LOW').then(probes => {
            expect(probes).to.have.length(PROBE_NAMES.length);
            expect(names(probes.filter(probe => probe.status.health === 'RED'))).to.deep.equal([]);
        });
    });

    it('gives a fix in the message of each probe that is not GREEN', () => {
        readProbes('LOW').then(probes => {
            // The Karaf SSH console of the Jahia image listens on every interface.
            expect(find(probes, 'HardeningKarafSshConsole').status.health).to.eq('YELLOW');
            probes
                .filter(probe => probe.status.health !== 'GREEN')
                .forEach(probe => {
                    expect(probe.status.message, `the message of ${probe.name}`).to.contain(' Fix: ');
                });
        });
    });

    it('keeps the probes of LOW severity out of the default health check', () => {
        readProbes('MEDIUM').then(probes => {
            expect(names(probes)).to.include('HardeningOperatingMode');
            expect(names(probes.filter(probe => probe.severity === 'LOW'))).to.deep.equal([]);
            expect(names(probes)).to.not.include('HardeningKarafSshConsole');
        });
    });
});
