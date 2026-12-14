package com.northwindlending.depreciationservice.adapters.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.northwindlending.depreciationservice.domain.Capitalisation;
import com.northwindlending.depreciationservice.domain.ExceptionStatus;
import com.northwindlending.depreciationservice.domain.HeldCapitalisation;
import com.northwindlending.depreciationservice.domain.NoticeOutcome;
import com.northwindlending.depreciationservice.domain.NoticeReason;
import com.northwindlending.depreciationservice.domain.NoticeRepository;
import com.northwindlending.depreciationservice.domain.NoticeType;
import com.northwindlending.depreciationservice.domain.ProfileNotice;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Keeps the notices of the Asset Register that reached Depreciation in the service's schema (DEP-BR-114). */
@ApplicationScoped
public class JpaNoticeRepository implements NoticeRepository {

    private static final String COLUMNS =
            "event_id, asset_id, legal_entity_id, notice_type, effective_date, received_at, outcome, reason,"
                    + " exception_status";

    private final EntityManager entityManager;
    private final ObjectMapper json;

    JpaNoticeRepository(EntityManager entityManager, ObjectMapper json) {
        this.entityManager = entityManager;
        this.json = json;
    }

    @Override
    public void add(ProfileNotice notice, String correlationId) {
        insert(notice, correlationId, null);
    }

    @Override
    public void addHeld(ProfileNotice notice, Capitalisation capitalisation, String correlationId) {
        insert(notice, correlationId, toJson(capitalisation));
    }

    private void insert(ProfileNotice notice, String correlationId, String capitalisation) {
        entityManager
                .createNativeQuery("INSERT INTO asset_notice (event_id, asset_id, legal_entity_id, notice_type,"
                        + " effective_date, received_at, outcome, reason, exception_status, correlation_id,"
                        + " capitalisation) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, CAST(?11 AS jsonb))")
                .setParameter(1, notice.noticeId())
                .setParameter(2, notice.assetId())
                .setParameter(3, notice.legalEntityId())
                .setParameter(4, notice.type().name())
                .setParameter(5, notice.effectiveDate())
                .setParameter(6, notice.receivedAt())
                .setParameter(7, notice.outcome().name())
                .setParameter(
                        8, notice.reason() == null ? null : notice.reason().name())
                .setParameter(
                        9,
                        notice.exceptionStatus() == null
                                ? null
                                : notice.exceptionStatus().name())
                .setParameter(10, correlationId)
                .setParameter(11, capitalisation)
                .executeUpdate();
    }

    @Override
    public boolean hasHeld(String assetId) {
        return ((Number) entityManager
                                .createNativeQuery("SELECT count(*) FROM asset_notice WHERE asset_id = ?1"
                                        + " AND exception_status = 'HELD'")
                                .setParameter(1, assetId)
                                .getSingleResult())
                        .longValue()
                > 0;
    }

    @Override
    public boolean isHeld(long id) {
        return ((Number) entityManager
                                .createNativeQuery("SELECT count(*) FROM asset_notice WHERE id = ?1"
                                        + " AND exception_status = 'HELD'")
                                .setParameter(1, id)
                                .getSingleResult())
                        .longValue()
                > 0;
    }

    @Override
    public List<HeldCapitalisation> held() {
        List<HeldCapitalisation> held = new ArrayList<>();
        for (Object row : entityManager
                .createNativeQuery("SELECT id, event_id, CAST(capitalisation AS text), correlation_id"
                        + " FROM asset_notice WHERE exception_status = 'HELD' ORDER BY id")
                .getResultList()) {
            Object[] columns = (Object[]) row;
            held.add(new HeldCapitalisation(
                    ((Number) columns[0]).longValue(), (UUID) columns[1], fromJson((String) columns[2]), (String)
                            columns[3]));
        }
        return held;
    }

    @Override
    public void release(long id, NoticeOutcome outcome, NoticeReason reason, ExceptionStatus status) {
        entityManager
                .createNativeQuery(
                        "UPDATE asset_notice SET outcome = ?2, reason = ?3, exception_status = ?4" + " WHERE id = ?1")
                .setParameter(1, id)
                .setParameter(2, outcome.name())
                .setParameter(3, reason.name())
                .setParameter(4, status.name())
                .executeUpdate();
    }

    @Override
    public NoticePage ofAsset(String assetId, int page, int size) {
        return page(" WHERE asset_id = ?1", List.of(assetId), "id DESC", page, size);
    }

    @Override
    public NoticePage exceptions(String legalEntityId, Optional<ExceptionStatus> status, int page, int size) {
        List<Object> parameters = new ArrayList<>(List.of(legalEntityId));
        StringBuilder where = new StringBuilder(" WHERE legal_entity_id = ?1");
        if (status.isPresent()) {
            parameters.add(status.get().name());
            where.append(" AND exception_status = ?2");
        } else {
            where.append(" AND exception_status IS NOT NULL");
        }
        return page(where.toString(), parameters, "id", page, size);
    }

    private NoticePage page(String where, List<Object> parameters, String order, int page, int size) {
        Query count = entityManager.createNativeQuery("SELECT count(*) FROM asset_notice" + where);
        bind(count, parameters);
        long total = ((Number) count.getSingleResult()).longValue();
        int limit = parameters.size() + 1;
        Query select = entityManager.createNativeQuery("SELECT " + COLUMNS + " FROM asset_notice" + where + " ORDER BY "
                + order + " LIMIT ?" + limit + " OFFSET ?" + (limit + 1));
        bind(select, parameters);
        select.setParameter(limit, size);
        select.setParameter(limit + 1, (long) page * size);
        List<ProfileNotice> items = new ArrayList<>();
        for (Object row : select.getResultList()) {
            items.add(toNotice((Object[]) row));
        }
        return new NoticePage(items, total);
    }

    private static void bind(Query query, List<Object> parameters) {
        for (int index = 0; index < parameters.size(); index++) {
            query.setParameter(index + 1, parameters.get(index));
        }
    }

    private static ProfileNotice toNotice(Object[] row) {
        return new ProfileNotice(
                (UUID) row[0],
                (String) row[1],
                (String) row[2],
                NoticeType.valueOf((String) row[3]),
                dateOf(row[4]),
                instantOf(row[5]),
                NoticeOutcome.valueOf((String) row[6]),
                row[7] == null ? null : NoticeReason.valueOf((String) row[7]),
                row[8] == null ? null : ExceptionStatus.valueOf((String) row[8]));
    }

    private static LocalDate dateOf(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof LocalDate date ? date : ((java.sql.Date) value).toLocalDate();
    }

    private static Instant instantOf(Object value) {
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof OffsetDateTime offset) {
            return offset.toInstant();
        }
        return ((Timestamp) value).toInstant();
    }

    private String toJson(Capitalisation capitalisation) {
        try {
            return json.writeValueAsString(capitalisation);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The held notice cannot be written as JSON", e);
        }
    }

    private Capitalisation fromJson(String text) {
        try {
            return json.readValue(text, Capitalisation.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The held notice is not JSON", e);
        }
    }
}
