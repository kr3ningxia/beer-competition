package com.beercompetition.service;

import com.beercompetition.competition.query.CompetitionQueryService;
import com.beercompetition.registration.entry.AdminEntryService;
import com.beercompetition.pojo.enums.EntryStatus;
import com.beercompetition.pojo.vo.AdminEntryVO;
import com.beercompetition.pojo.vo.CompetitionDetailVO;
import com.beercompetition.pojo.vo.CompetitionVO;
import com.beercompetition.testsupport.BeerCompetitionTestData;
import com.beercompetition.testsupport.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class CanceledEntryVisibilityIntegrationTest extends IntegrationTestBase {

    @Autowired
    private BeerCompetitionTestData testData;

    @Autowired
    private CompetitionQueryService competitionQueryService;

    @Autowired
    private AdminEntryService adminEntryService;

    @Test
    void analyticsAndEntryPagesExcludeCanceledEntries() {
        BeerCompetitionTestData.Fixture fixture = testData.createFixture(testRun);
        var canceledEntry = testData.createEntry(testRun, fixture.competition().getId(),
                fixture.portalA().brewery().getId(), fixture.category().getId(),
                testRun + "-已取消测试酒款", EntryStatus.CANCELED, false);
        asAdmin(1L);

        var analytics = competitionQueryService.getCompetitionAnalytics(fixture.competition().getId());
        assertThat(analytics.getSummary().getTotalEntries()).isEqualTo(3);
        assertThat(analytics.getSummary().getRegisteredEntries()).isEqualTo(3);
        assertThat(analytics.getSummary().getPendingPaymentEntries()).isZero();
        assertThat(analytics.getSummary().getTestRecordCount()).isZero();
        assertThat(analytics.getRegistration().getCategories())
                .singleElement()
                .satisfies(bucket -> assertThat(bucket.getCount()).isEqualTo(3));

        CompetitionDetailVO detail = competitionQueryService.getCompetitionDetail(fixture.competition().getId());
        assertThat(detail.getEntriesSummary().getTotal()).isEqualTo(3);
        assertThat(detail.getEntriesSummary().getRegistered()).isEqualTo(3);
        assertThat(detail.getEntriesSummary().getCanceled()).isEqualTo(1);
        assertThat(detail.getEntries())
                .extracting(entry -> entry.getId())
                .doesNotContain(canceledEntry.getId());

        var adminEntries = adminEntryService.listAdminEntries(fixture.competition().getId(), null,
                null, null, null, null, null, null, 1, 30);
        assertThat(adminEntries.getTotal()).isEqualTo(3);
        assertThat(adminEntries.getRecords())
                .extracting(AdminEntryVO::getId)
                .doesNotContain(canceledEntry.getId());

        var canceledEntries = adminEntryService.listAdminEntries(fixture.competition().getId(), "CANCELED",
                null, null, null, null, null, null, 1, 30);
        assertThat(canceledEntries.getTotal()).isEqualTo(1);
        assertThat(canceledEntries.getRecords())
                .extracting(AdminEntryVO::getId)
                .containsExactly(canceledEntry.getId());

        CompetitionVO listItem = competitionQueryService.listCompetitions(false).stream()
                .filter(item -> item.getId().equals(fixture.competition().getId()))
                .findFirst()
                .orElseThrow();
        assertThat(listItem.getEntriesSummary().getTotal()).isEqualTo(3);
        assertThat(listItem.getEntriesSummary().getCanceled()).isEqualTo(1);
    }
}
