package vn.t3tarot.api.credit.wallet.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.DAY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.FIRST_MILLI_OF_NEXT_DAY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.LAST_MILLI_OF_DAY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.USER_A;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.clockAt;

import org.junit.jupiter.api.Test;
import vn.t3tarot.api.credit.wallet.repository.UserActivityHotPathRepository;

class RecordUserActivityTest {

    private final UserActivityHotPathRepository activity = mock(UserActivityHotPathRepository.class);

    @Test
    void recordsTheVietnamDateBeforeMidnight() {
        new RecordUserActivity(clockAt(LAST_MILLI_OF_DAY), activity).execute(USER_A);

        verify(activity).insertIfAbsent(USER_A, DAY);
    }

    @Test
    void recordsTheNextVietnamDateAtMidnight() {
        new RecordUserActivity(clockAt(FIRST_MILLI_OF_NEXT_DAY), activity).execute(USER_A);

        verify(activity).insertIfAbsent(USER_A, DAY.plusDays(1));
    }
}
