package vn.t3tarot.api.content.kbadmin.enumeration;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MeaningTransitionTest {

    @Test
    void approveWithoutPublishMovesDraftToReviewed() {
        MeaningTransition transition = MeaningTransition.approve(false);

        assertThat(transition).isEqualTo(MeaningTransition.APPROVE);
        assertThat(transition.getFromStatus()).isEqualTo(MeaningStatus.DRAFT);
        assertThat(transition.getToStatus()).isEqualTo(MeaningStatus.REVIEWED);
        assertThat(transition.getAuditAction()).isEqualTo("KB_MEANING_REVIEWED");
        assertThat(transition.recordsReviewer()).isTrue();
        assertThat(transition.setsPublishedAt()).isFalse();
    }

    @Test
    void approveWithPublishMovesDraftStraightToPublished() {
        MeaningTransition transition = MeaningTransition.approve(true);

        assertThat(transition).isEqualTo(MeaningTransition.APPROVE_AND_PUBLISH);
        assertThat(transition.getToStatus()).isEqualTo(MeaningStatus.PUBLISHED);
        assertThat(transition.getAuditAction()).isEqualTo("KB_MEANING_REVIEWED");
        assertThat(transition.recordsReviewer()).isTrue();
        assertThat(transition.setsPublishedAt()).isTrue();
    }

    @Test
    void publishMovesReviewedToPublishedWithoutTouchingTheReviewer() {
        MeaningTransition transition = MeaningTransition.PUBLISH;

        assertThat(transition.getFromStatus()).isEqualTo(MeaningStatus.REVIEWED);
        assertThat(transition.getToStatus()).isEqualTo(MeaningStatus.PUBLISHED);
        assertThat(transition.getAuditAction()).isEqualTo("KB_MEANING_PUBLISHED");
        assertThat(transition.recordsReviewer()).isFalse();
        assertThat(transition.setsPublishedAt()).isTrue();
    }
}
