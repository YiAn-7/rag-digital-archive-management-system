package cn.edu.archive.audit;

import cn.edu.archive.auth.AuthControllerTest;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuditServiceTest extends AuthControllerTest {
    private static final String SCHEMA=newSchema();
    @DynamicPropertySource static void databaseProperties(DynamicPropertyRegistry properties)throws Exception{database(properties,SCHEMA);}
    @AfterAll static void cleanupDatabase()throws Exception{cleanup(SCHEMA);}

    @Test
    void recordsSuccessDeniedAndCitationReferencesAndSearchesByActorTargetAndTime() {
        Instant start=Instant.now().minusSeconds(2);
        long success=audit().recordWithCitations(101L,"RAG_ASK","RAG_QA",null,"SUCCESS","trace-a",List.of("chunk-1","chunk-2","chunk-1"));
        long denied=audit().record(101L,"LOAN_GRANT","LOAN",42L,"DENIED","trace-b");
        audit().record(103L,"ARCHIVE_APPROVE","ARCHIVE_VERSION",88L,"SUCCESS","trace-c");

        assertThat(audit().search(101L,null,null,null,start,null,0,50)).hasSize(2);
        assertThat(audit().search(null,"LOAN_GRANT","LOAN",42L,start,Instant.now().plusSeconds(1),0,50))
                .singleElement().satisfies(row->{assertThat(row.get("result")).isEqualTo("DENIED");assertThat(row.get("traceId")).isEqualTo("trace-b");});
        assertThat(audit().citations(success)).containsExactly("chunk-1","chunk-2");
        assertThat(audit().citations(denied)).isEmpty();
        long noCitations=audit().recordWithCitations(null,"ARCHIVE_READ","ARCHIVE",null,"SUCCESS","trace-null",null);
        long blanks=audit().recordWithCitations(101L,"RAG_ASK","RAG_QA",null,"SUCCESS","trace-blanks",
                java.util.Arrays.asList(null,"","chunk-visible","chunk-visible"));
        assertThat(audit().citations(noCitations)).isEmpty();
        assertThat(audit().citations(blanks)).containsExactly("chunk-visible");
        assertThat(audit().search(null,null,null,null,null,null,1,1)).hasSize(1);
        assertThatThrownBy(()->audit().record(101L,"bad action","LOAN",1L,"SUCCESS","trace"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->audit().record(101L,"ACTION","LOAN",1L,"UNKNOWN","trace"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->audit().record(101L,null,"LOAN",1L,"SUCCESS","trace"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->audit().record(101L,"ACTION"," ",1L,"SUCCESS","trace"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->audit().record(101L,"ACTION","LOAN",1L,"SUCCESS"," "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->audit().record(101L,"ACTION","LOAN",1L,"SUCCESS","x".repeat(65)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->audit().search(null,null,null,null,Instant.now(),Instant.now().minusSeconds(1),0,10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->audit().search(null,null,null,null,null,null,-1,10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->audit().search(null,null,null,null,null,null,0,101)).isInstanceOf(IllegalArgumentException.class);
    }

    private AuditService audit(){return new AuditService(jdbc);}
}
