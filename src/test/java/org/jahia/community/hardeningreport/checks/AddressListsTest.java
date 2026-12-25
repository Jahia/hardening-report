package org.jahia.community.hardeningreport.checks;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class AddressListsTest {
    private static final String KEY = "addresses";

    @Test
    void entriesAreSeparatedByCommasOrSpacesAndTheEmptyOnesAreLeftOut() {
        Optional<Map<String, String>> config = Optional.of(Map.of(KEY, " 10.0.0.0/8,, 192.168.1.10  ::1 ,"));

        List<String> entries = AddressLists.entries(config, KEY);

        assertThat(entries).containsExactly("10.0.0.0/8", "192.168.1.10", "::1");
    }

    @Test
    void anAbsentSettingHasNoEntry() {
        assertThat(AddressLists.entries(Optional.empty(), KEY)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0.0.0/0", "::/0", "10.1.2.3/00", "0.0.0.0/+0", "0.0.0.0/-0"})
    void aBlockWhosePrefixReadsAsZeroCoversEveryAddress(String entry) {
        assertThat(AddressLists.coverEveryAddress(List.of("10.0.0.1", entry))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0.0.0/1", "10.0.0.0/8", "10.0.0.1", "10.0.0.0/", "10.0.0.0/zero", "10.0.0.0/8/0", "/"})
    void aBlockWhosePrefixDoesNotReadAsZeroDoesNotCoverEveryAddress(String entry) {
        assertThat(AddressLists.coverEveryAddress(List.of(entry))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0.0.0/1", "128.0.0.0/1", "10.0.0.0/7", "::/1", "2001:db8::/15", "0.0.0.0/0"})
    void aBlockWithAVeryShortPrefixCoversAVeryLargeRange(String entry) {
        assertThat(AddressLists.coverVeryLargeRange(List.of("10.0.0.1", entry))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"10.0.0.0/8", "10.0.0.0/32", "2001:db8::/16", "2001:db8::/128", "10.0.0.1", "::1",
            "10.0.0.0/-1", "10.0.0.0/", "10.0.0.0/x", "10.0.0.0/99999999999", "10.0.0.0/8/0"})
    void aBlockWithoutAVeryShortPrefixDoesNotCoverAVeryLargeRange(String entry) {
        assertThat(AddressLists.coverVeryLargeRange(List.of(entry))).isFalse();
    }

    @Test
    void theDescriptionOfAVeryShortPrefixGivesTheTwoThresholds() {
        assertThat(AddressLists.VERY_SHORT_PREFIX).contains("/" + AddressLists.IPV4_MIN_PREFIX, "/" + AddressLists.IPV6_MIN_PREFIX);
        assertThat(AddressLists.IPV4_MIN_PREFIX).isEqualTo(8);
        assertThat(AddressLists.IPV6_MIN_PREFIX).isEqualTo(16);
    }
}
