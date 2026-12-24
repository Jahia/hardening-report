package org.jahia.community.hardeningreport.checks;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;

/** Reads a setting that lists client addresses and CIDR blocks, such as {@code 10.0.0.0/8, 2001:db8::/32}. */
final class AddressLists {
    /** An IPv4 block with a prefix shorter than this one holds more than 16 million addresses. */
    static final int IPV4_MIN_PREFIX = 8;
    /** The same limit for an IPv6 block: a provider normally gets a /32, and a site a /48. */
    static final int IPV6_MIN_PREFIX = 16;
    /** Names the blocks that {@link #coverVeryLargeRange} finds, for the message of a check. */
    static final String VERY_SHORT_PREFIX = "a block with a prefix shorter than /" + IPV4_MIN_PREFIX
            + " for IPv4 or /" + IPV6_MIN_PREFIX + " for IPv6";
    private static final String SEPARATORS = "[,\\s]+";
    private static final char PREFIX_MARK = '/';
    private static final char IPV6_MARK = ':';

    private AddressLists() {
    }

    /** @return the entries of the setting, separated by commas or spaces, without the empty ones */
    static List<String> entries(Optional<Map<String, String>> config, String key) {
        return Arrays.stream(Configs.value(config, key).split(SEPARATORS)).filter(entry -> !entry.isEmpty())
                .collect(Collectors.toList());
    }

    /** @return true when an entry is a block with the prefix length 0, which holds every IPv4 or IPv6 address */
    static boolean coverEveryAddress(List<String> entries) {
        return entries.stream().anyMatch(entry -> isShorterThan(entry, 1));
    }

    /**
     * Two blocks with the prefix length 1 hold every address, so a prefix length of 0 is not the only wide one.
     *
     * @return true when an entry is a block with a prefix shorter than {@link #IPV4_MIN_PREFIX} for an IPv4
     *         block, or than {@link #IPV6_MIN_PREFIX} for an IPv6 block
     */
    static boolean coverVeryLargeRange(List<String> entries) {
        return entries.stream().anyMatch(
                entry -> isShorterThan(entry, entry.indexOf(IPV6_MARK) < 0 ? IPV4_MIN_PREFIX : IPV6_MIN_PREFIX));
    }

    private static boolean isShorterThan(String entry, int minimum) {
        OptionalInt length = prefixLength(entry);
        return length.isPresent() && length.getAsInt() < minimum;
    }

    /**
     * Reads the prefix length as {@link Integer#parseInt} does, because the MFA modules read it so: {@code +0} and
     * {@code -0} are 0. A text that is not a number, or a negative number, is no prefix length: the modules that
     * own the lists refuse such an entry, so it allows no address.
     *
     * @return the prefix length of a block, empty for a single address and for an entry that cannot be read
     */
    private static OptionalInt prefixLength(String entry) {
        int mark = entry.indexOf(PREFIX_MARK);
        if (mark < 0) {
            return OptionalInt.empty();
        }
        try {
            int length = Integer.parseInt(entry.substring(mark + 1));
            return length < 0 ? OptionalInt.empty() : OptionalInt.of(length);
        } catch (NumberFormatException e) {
            return OptionalInt.empty();
        }
    }
}
