package com.beatbound.dto;

import com.beatbound.exception.InvalidRequestException;

/**
 * The cursor for keyset pagination: the sort_order of the last song on a page. The next page is
 * "WHERE sort_order > cursor ORDER BY sort_order LIMIT n", which costs the same on any page
 * because it starts from an index lookup instead of stepping over every earlier row like OFFSET.
 *
 * Clients should treat it as an opaque string and only pass back what the API returned, so the
 * encoding can change later without breaking them.
 */
public final class PageCursor {

    private PageCursor() {}

    public static String encode(int sortOrder) {
        return Integer.toString(sortOrder);
    }

    /** @throws InvalidRequestException if the cursor isn't one the API could have returned */
    public static int decode(String cursor) {
        try {
            int sortOrder = Integer.parseInt(cursor);
            if (sortOrder >= 0) {
                return sortOrder;
            }
        } catch (NumberFormatException e) {
            // fall through
        }
        throw new InvalidRequestException("invalid cursor");
    }
}
