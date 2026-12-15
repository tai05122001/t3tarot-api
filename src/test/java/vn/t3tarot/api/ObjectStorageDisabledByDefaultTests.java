package vn.t3tarot.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import vn.t3tarot.api.common.storage.ObjectStorage;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ObjectStorageDisabledByDefaultTests {

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    void hasNoObjectStorageBeanWithoutStorageConfiguration() {
        assertThat(applicationContext.getBeanNamesForType(ObjectStorage.class)).isEmpty();
    }
}
