package edu.uec.utms.security;

import java.util.UUID;

/** Identity module exposes principals to the security layer without a bean cycle. */
public interface CurrentUserProvider {

    CurrentUser load(UUID userId);
}
