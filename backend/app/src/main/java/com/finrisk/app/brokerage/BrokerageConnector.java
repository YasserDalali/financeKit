package com.finrisk.app.brokerage;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Read-only access to a user's brokerage accounts (Interactive Brokers, Fidelity, maybe Robinhood), meant to be
 * implemented once through an aggregator such as SnapTrade. Synced accounts are stored with source = BROKER and the
 * broker's ids, so trades are deduplicated on (account, external id) and never edited by hand.
 * Not implemented yet: this is the seam the first adapter plugs into.
 */
public interface BrokerageConnector {
    String name();

    List<BrokerAccount> accounts(String userConnectionId);

    List<BrokerPosition> positions(String userConnectionId, String brokerAccountId);

    List<BrokerTrade> trades(String userConnectionId, String brokerAccountId, LocalDate since);

    record BrokerAccount(String externalId, String institution, String name, double cash, String currency) {}

    record BrokerPosition(String symbol, double quantity, Double averageCost) {}

    record BrokerTrade(String externalId, String symbol, String side, double quantity, double price, OffsetDateTime at) {}
}
