CREATE TABLE Collector (
    collector_id INTEGER PRIMARY KEY,
    username TEXT NOT NULL UNIQUE,
    email TEXT NOT NULL UNIQUE,
    role TEXT NOT NULL DEFAULT 'collector'
        CHECK (role IN ('collector', 'admin'))
);

CREATE TABLE League (
    league_id INTEGER PRIMARY KEY,
    name TEXT NOT NULL,
    country TEXT NOT NULL,
    UNIQUE (name, country)
);

CREATE TABLE Team (
    team_id INTEGER PRIMARY KEY,
    name TEXT NOT NULL,
    country TEXT NOT NULL,
    UNIQUE (name, country)
);

CREATE TABLE Player (
    player_id INTEGER PRIMARY KEY,
    name TEXT NOT NULL,
    nationality TEXT NOT NULL
);

CREATE TABLE CardSet (
    set_id INTEGER PRIMARY KEY,
    name TEXT NOT NULL,
    publisher TEXT NOT NULL,
    season INTEGER NOT NULL,
    UNIQUE (publisher, name, season)
);

CREATE TABLE Card (
    card_id INTEGER PRIMARY KEY,
    card_number TEXT NOT NULL,
    variant TEXT NOT NULL DEFAULT 'Base',
    set_id INTEGER NOT NULL REFERENCES CardSet(set_id),
    player_id INTEGER NOT NULL REFERENCES Player(player_id),
    team_id INTEGER NOT NULL REFERENCES Team(team_id),
    league_id INTEGER NOT NULL REFERENCES League(league_id),
    UNIQUE (set_id, card_number, variant)
);

CREATE TABLE CardCopy (
    copy_id INTEGER PRIMARY KEY,
    card_id INTEGER NOT NULL REFERENCES Card(card_id),
    owner_id INTEGER NOT NULL REFERENCES Collector(collector_id),
    condition TEXT NOT NULL
        CHECK (condition IN
            ('Mint', 'Near Mint', 'Excellent', 'Good', 'Poor')),
    acquisition_date DATE NOT NULL,
    available_for_trade BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE TradeOffer (
    trade_id INTEGER PRIMARY KEY,
    sender_id INTEGER NOT NULL REFERENCES Collector(collector_id),
    recipient_id INTEGER NOT NULL REFERENCES Collector(collector_id),
    status TEXT NOT NULL DEFAULT 'pending'
        CHECK (status IN
            ('pending', 'completed', 'rejected', 'cancelled')),
    creation_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completion_date TIMESTAMP,

    CHECK (sender_id <> recipient_id),

    CHECK (
        (status = 'completed'
            AND completion_date IS NOT NULL
            AND completion_date >= creation_date)
        OR
        (status <> 'completed' AND completion_date IS NULL)
    )
);


-- Collector WANTS Card
CREATE TABLE Wishlist (
    collector_id INTEGER REFERENCES Collector(collector_id),
    card_id INTEGER REFERENCES Card(card_id),
    PRIMARY KEY (collector_id, card_id)
);

CREATE TABLE TradeContent (
    trade_id INTEGER REFERENCES TradeOffer(trade_id),
    copy_id INTEGER REFERENCES CardCopy(copy_id),
    side TEXT NOT NULL CHECK (side IN ('sender', 'recipient')),
    PRIMARY KEY (trade_id, copy_id)
);

-- Search a collector's collection
CREATE INDEX copy_owner_card_idx
    ON CardCopy(owner_id, card_id);
-- Find available copies of a card
CREATE INDEX copy_card_available_idx
    ON CardCopy(card_id, available_for_trade);

-- Filter cards by player, team, or league
CREATE INDEX card_player_idx 
ON Card(player_id);

CREATE INDEX card_team_idx 
ON Card(team_id);

CREATE INDEX card_league_idx 
ON Card(league_id);

-- Find collectors who want a card
CREATE INDEX wishlist_card_idx 
ON Wishlist(card_id);

-- Find a collector's sent and received offers
CREATE INDEX trade_sender_idx 
ON TradeOffer(sender_id);

CREATE INDEX trade_recipient_idx 
ON TradeOffer(recipient_id);

-- Find offers containing a particular copy
CREATE INDEX tradecontent_copy_idx 
ON TradeContent(copy_id);