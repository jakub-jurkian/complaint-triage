package com.complainttriage.rules;

/** Where a ticket goes; decided only by the decision rules. */
public enum Route {
    TEAM_LEAD,
    SENIOR_AGENT,
    AUTOMATIC_REPLY,
    AGENT
}
