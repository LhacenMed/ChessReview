package com.lhacenmed.chessreview.games

/** A player of a platform. country: two letters, null if unknown; membership: "gold", "platinum", "diamond", or another that
 *  has no badge here; flair: the address of the picture they chose to have by their name, flairName: what it is;
 *  joined: in seconds. */
data class Player(val username: String, val avatar: String?, val country: String?, val title: String?, val membership: String? = null, val flair: String? = null,
                  val flairName: String? = null, val name: String? = null, val joined: Long? = null, val followers: Int? = null)

/** Something a player is on their platform. id: "staff", "titled", "diamond"...; more: "International Master", "Since Nov 29, 2021". */
data class Badge(val id: String, val name: String, val more: String?)

/** Days in a row with a game. flame: the address of the picture for that many; color: that of its card. */
data class Streak(val days: Int, val flame: String, val color: Int)

/** What a player's page shows; what is missing is not shown. friends: null if they keep those to themselves; puzzles: the tier
 *  ("stone") and the level in it; league: its code ("silver") and its name; ratings: by time class, and "puzzles", in the
 *  page's order. */
data class About(val location: String? = null, val status: String? = null, val views: Int? = null, val friends: Int? = null, val badges: List<Badge> = emptyList(),
                 val streak: Streak? = null, val puzzles: Pair<String, Int>? = null, val league: Pair<String, String>? = null, val ratings: List<Pair<String, Int>> = emptyList())
