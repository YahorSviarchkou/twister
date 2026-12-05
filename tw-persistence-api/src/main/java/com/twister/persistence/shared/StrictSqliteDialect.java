package com.twister.persistence.shared;

import static org.hibernate.type.SqlTypes.BIGINT;
import static org.hibernate.type.SqlTypes.BINARY;
import static org.hibernate.type.SqlTypes.BIT;
import static org.hibernate.type.SqlTypes.BLOB;
import static org.hibernate.type.SqlTypes.BOOLEAN;
import static org.hibernate.type.SqlTypes.CHAR;
import static org.hibernate.type.SqlTypes.CLOB;
import static org.hibernate.type.SqlTypes.DOUBLE;
import static org.hibernate.type.SqlTypes.ENUM;
import static org.hibernate.type.SqlTypes.FLOAT;
import static org.hibernate.type.SqlTypes.INTEGER;
import static org.hibernate.type.SqlTypes.LONG32NVARCHAR;
import static org.hibernate.type.SqlTypes.LONG32VARBINARY;
import static org.hibernate.type.SqlTypes.LONG32VARCHAR;
import static org.hibernate.type.SqlTypes.LONGNVARCHAR;
import static org.hibernate.type.SqlTypes.LONGVARBINARY;
import static org.hibernate.type.SqlTypes.LONGVARCHAR;
import static org.hibernate.type.SqlTypes.NAMED_ENUM;
import static org.hibernate.type.SqlTypes.NCHAR;
import static org.hibernate.type.SqlTypes.NCLOB;
import static org.hibernate.type.SqlTypes.NVARCHAR;
import static org.hibernate.type.SqlTypes.REAL;
import static org.hibernate.type.SqlTypes.SMALLINT;
import static org.hibernate.type.SqlTypes.TINYINT;
import static org.hibernate.type.SqlTypes.UUID;
import static org.hibernate.type.SqlTypes.VARBINARY;
import static org.hibernate.type.SqlTypes.VARCHAR;

import org.hibernate.community.dialect.SQLiteDialect;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;

/**
 * SQLite with {@code STRICT} tables (tw-docs/adr/0009), which accept only {@code INTEGER}, {@code TEXT}, {@code REAL}
 * and {@code BLOB}. The stock dialect expects {@code bigint}, {@code boolean} or {@code varchar(n)}, so schema
 * validation would reject such columns; here each type maps to the storage class it is kept in, without a length.
 *
 * <p>Timestamps and prices never reach the dialect as such: converters store them as text and minor units.
 */
public class StrictSqliteDialect extends SQLiteDialect {

    public StrictSqliteDialect() {}

    public StrictSqliteDialect(DialectResolutionInfo info) {
        super(info);
    }

    @Override
    protected String columnType(int sqlTypeCode) {
        return switch (sqlTypeCode) {
            case BOOLEAN, BIT, TINYINT, SMALLINT, INTEGER, BIGINT -> "integer";
            case CHAR,
                    NCHAR,
                    VARCHAR,
                    NVARCHAR,
                    LONGVARCHAR,
                    LONGNVARCHAR,
                    LONG32VARCHAR,
                    LONG32NVARCHAR,
                    CLOB,
                    NCLOB,
                    UUID,
                    ENUM,
                    NAMED_ENUM -> "text";
            case FLOAT, REAL, DOUBLE -> "real";
            case BINARY, VARBINARY, LONGVARBINARY, LONG32VARBINARY, BLOB -> "blob";
            default -> super.columnType(sqlTypeCode);
        };
    }
}
