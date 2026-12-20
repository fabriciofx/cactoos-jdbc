/*
 * SPDX-FileCopyrightText: Copyright (C) 2018-2026 Fabrício Barros Cabral
 * SPDX-License-Identifier: MIT
 */
package com.github.fabriciofx.cactoos.jdbc.source;

import com.github.fabriciofx.cactoos.jdbc.Session;
import com.github.fabriciofx.cactoos.jdbc.Source;
import com.github.fabriciofx.cactoos.jdbc.param.BoolParam;
import com.github.fabriciofx.cactoos.jdbc.param.DateParam;
import com.github.fabriciofx.cactoos.jdbc.param.DecimalParam;
import com.github.fabriciofx.cactoos.jdbc.param.IntParam;
import com.github.fabriciofx.cactoos.jdbc.param.TextParam;
import com.github.fabriciofx.cactoos.jdbc.query.NamedQuery;
import com.github.fabriciofx.cactoos.jdbc.query.QueryOf;
import com.github.fabriciofx.cactoos.jdbc.statement.Insert;
import com.github.fabriciofx.cactoos.jdbc.statement.Select;
import com.github.fabriciofx.cactoos.jdbc.statement.Update;
import com.github.fabriciofx.fake.db.source.H2Source;
import com.github.fabriciofx.fake.db.text.RandomName;
import com.github.fabriciofx.fake.logger.FakeLogger;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.ZoneId;
import org.cactoos.text.Replaced;
import org.cactoos.text.TextOf;
import org.junit.jupiter.api.Test;
import org.llorllale.cactoos.matchers.Assertion;
import org.llorllale.cactoos.matchers.HasString;
import org.llorllale.cactoos.matchers.Matches;
import org.llorllale.cactoos.matchers.MatchesRegex;

/**
 * Logged Source tests.
 *
 * @since 0.9.0
 */
final class LoggedTest {

    @Test
    void logSourceAndSessionsStatements() throws Exception {
        final String database = new RandomName().asString();
        final FakeLogger logger = new FakeLogger();
        final Source source = new Logged(
            new NoAuth(new H2Source(database)),
            "test",
            logger
        );
        source.url();
        source.password();
        final Session first = source.session();
        first.autocommit(false);
        final Session second = source.session();
        second.autocommit(true);
        first.close();
        second.close();
        new Assertion<>(
            "must log source and sessions",
            new HasString(
                """
                [test] Source retrieve url: 'jdbc:h2:mem:%s'
                [test] Source retrieve password: '********'
                [test] Session[#0] opened
                [test] Session[#0] autocommit disabled
                [test] Session[#1] opened
                [test] Session[#1] autocommit enabled
                [test] Session[#0] closed
                [test] Session[#1] closed
                """.formatted(database)
            ),
            new Matches<>(
                new Replaced(
                    new TextOf(logger.toString()),
                    "\\r",
                    ""
                )
            )
        ).affirm();
    }

    @Test
    void logAllSelectSteps() throws Exception {
        final FakeLogger logger = new FakeLogger();
        final Source source = new Logged(
            new NoAuth(new H2Source(new RandomName().asString())),
            "test",
            logger
        );
        try (Session session = source.session()) {
            new Update(
                session,
                new QueryOf(
                    """
                    CREATE TABLE person (id INT, name VARCHAR(30), \
                    created_at DATE, city VARCHAR(20), working \
                    BOOLEAN, height DECIMAL(20,2), PRIMARY KEY (id))\
                    """
                )
            ).execute();
            new Insert(
                session,
                new NamedQuery(
                    """
                    INSERT INTO person (id, name, created_at, city, \
                    working, height) VALUES (:id, :name, :created_at, \
                    :city, :working, :height)\
                    """,
                    new IntParam("id", 1),
                    new TextParam("name", "Rob Pike"),
                    new DateParam(
                        "created_at",
                        LocalDate.now(ZoneId.systemDefault())
                    ),
                    new TextParam("city", "San Francisco"),
                    new BoolParam("working", true),
                    new DecimalParam("height", "1.86")
                )
            ).execute();
            try (
                ResultSet rset = new Select(
                    session,
                    new NamedQuery(
                        "SELECT id, name FROM person WHERE id = :id",
                        new IntParam("id", 1)
                    )
                ).execute()
            ) {
                if (rset.next()) {
                    rset.getString("name");
                }
            }
        }
        new Assertion<>(
            "must log if session has been opened and closed",
            new MatchesRegex(
                """
                (?s)\\[test\\] Session\\[#0\\] opened.*\
                \\[test\\] Session\\[#0\\] closed\\s+\
                """
            ),
            new Matches<>(new TextOf(logger.toString()))
        ).affirm();
        new Assertion<>(
            "must log if PreparedStatement[#0] has been prepared and closed",
            new MatchesRegex(
                """
                (?s).*\\[test\\] Session\\[#0\\] prepared \
                PreparedStatement\\[#0\\].*\
                \\[test\\] PreparedStatement\\[#0\\] closed.*\
                """
            ),
            new Matches<>(new TextOf(logger.toString()))
        ).affirm();
        new Assertion<>(
            "must log if PreparedStatement[#0] executed an update",
            new MatchesRegex(
                """
                (?s).*\\[test\\] PreparedStatement\\[#0\\] executed an update \
                and returned '0'.*\
                """
            ),
            new Matches<>(new TextOf(logger.toString()))
        ).affirm();
        new Assertion<>(
            "must log if PreparedStatement[#1] has been prepared and closed",
            new MatchesRegex(
                """
                (?s).*\\[test\\] Session\\[#0\\] prepared \
                PreparedStatement\\[#1\\].*\
                \\[test\\] PreparedStatement\\[#1\\] closed.*\
                """
            ),
            new Matches<>(new TextOf(logger.toString()))
        ).affirm();
        new Assertion<>(
            "must log if PreparedStatement[#1] executed an insert",
            new MatchesRegex(
                """
                (?s).*\\[test\\] PreparedStatement\\[#1\\] executed \
                and returned 'false'.*\
                """
            ),
            new Matches<>(new TextOf(logger.toString()))
        ).affirm();
        new Assertion<>(
            "must log if PreparedStatement[#2] has been prepared and closed",
            new MatchesRegex(
                """
                (?s).*\\[test\\] Session\\[#0\\] prepared \
                PreparedStatement\\[#2\\].*\
                \\[test\\] PreparedStatement\\[#2\\] closed.*\
                """
            ),
            new Matches<>(new TextOf(logger.toString()))
        ).affirm();
        new Assertion<>(
            "must log if PreparedStatement[#2] retrieved a ResultSet[#0]",
            new MatchesRegex(
                """
                (?s).*\\[test\\] PreparedStatement\\[#2\\] retrieved a \
                ResultSet\\[#0\\].*\
                """
            ),
            new Matches<>(new TextOf(logger.toString()))
        ).affirm();
        new Assertion<>(
            "must log if ResultSet[#0] has been closed",
            new HasString("[test] ResultSet[#0] closed"),
            new Matches<>(new TextOf(logger.toString()))
        ).affirm();
    }
}
