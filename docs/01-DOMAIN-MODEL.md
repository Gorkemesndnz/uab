# Domain Model — Entity'ler ve İlişkiler

## 1. Enum'lar

```java
public enum Role {
    ADMIN,
    CANDIDATE
}

public enum ResultStatus {
    PENDING,    // beklemede
    APPROVED,   // onaylandı / sonuç açıklandı
    REJECTED    // reddedildi
}

public enum ExamStatus {
    ACTIVE,
    PASSIVE
}

public enum AuditAction {
    CREATE,
    UPDATE,
    DELETE,
    LOGIN_SUCCESS,
    LOGIN_FAILURE,
    EXCEL_IMPORT
}
```

Not: `ResultStatus` durumuna bakılmaksızın `explanation` alanı her zaman admin
tarafından serbestçe girilebilir (örn. APPROVED + "X belgesini getir", PENDING +
"2. sıradasınız"). Statüye bağlı zorunluluk yok.

## 2. Entity'ler

### 2.1 User (tek entity, role ile ayrım)

```java
@Entity
@Table(name = "users")
public class User {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 11)
    private String tcNo;              // TC kimlik no — hem login kimliği hem sonuç eşleştirme anahtarı

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;                // ADMIN | CANDIDATE

    @Column(nullable = false)
    private boolean active = true;    // hesap aktif/pasif (admin devre dışı bırakabilir)

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
```

**Neden `username` alanı yok?** Bkz. [ADR-0011](adr/0011-tc-no-only-login-no-registration.md).
Bu proje kapsamında kayıt ekranı yok; login **sadece TC no + şifre** ile yapılır,
TC no aynı zamanda kimlik/login anahtarıdır. İki kullanıcı (1 admin, 1 aday)
sabit seed verisiyle DB'ye önceden eklenir:

| Rol | TC No | Şifre |
|---|---|---|
| CANDIDATE | `12345678901` | `123456789` |
| ADMIN | `11111111111` | `111111111` |

Gerçek hayatta aday e-Devlet üzerinden, admin farklı bir kimlik doğrulama
yöntemiyle girecek — bu proje canlıya alınmayacağı için giriş tarafı bilinçli
olarak sadeleştirildi; amaç Spring Security'nin genel kullanımını (filter
chain, role-based authorization, JWT) öğrenmek, gerçekçi bir auth akışı kurmak
değil.

### 2.2 Exam (Sınav tanımı)

```java
@Entity
@Table(name = "exams")
public class Exam {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String examName;          // sınav adı

    @Column(nullable = false, unique = true)
    private String examCode;          // sınav kodu

    @Column(nullable = false)
    private LocalDate examDate;       // sınav tarihi

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExamStatus status = ExamStatus.ACTIVE;   // aktif/pasif

    @CreationTimestamp
    private LocalDateTime createdAt;  // ekleme tarihi

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
```

### 2.3 ExamResult (Aday-Sınav sonuç kaydı)

```java
@Entity
@Table(name = "exam_results",
       uniqueConstraints = @UniqueConstraint(columnNames = {"exam_id", "candidate_tc_no"}))
public class ExamResult {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exam_id", nullable = false)
    private Exam exam;

    @Column(name = "candidate_tc_no", nullable = false, length = 11)
    private String candidateTcNo;      // User.tcNo ile eşleşir (FK değil — kayıtsız aday da olabilir)

    @Column(nullable = false)
    private String candidateFullName;  // Excel'den/admin formundan gelen ad-soyad (denormalize, hız + geçmiş kayıt bütünlüğü için)

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ResultStatus status = ResultStatus.PENDING;

    @Column(columnDefinition = "TEXT")
    private String explanation;        // her statüde admin serbestçe girebilir

    @CreationTimestamp
    private LocalDateTime createdAt;   // sisteme ekleme tarihi

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    @Column(nullable = false)
    private UUID createdByAdminId;     // hangi admin girdi (audit iz bağlantısı)
}
```

**Neden `candidateTcNo` FK değil de ayrı bir kolon?** Excel'de gelen aday henüz
sisteme kayıt olmamış olabilir (kayıt sırası garanti değil). Uygulama seviyesinde
`ExamResultService`, aday login olduğunda `user.tcNo == exam_results.candidate_tc_no`
eşleşmesiyle sonuçları listeler. Bu esnekliği JPA `@ManyToOne` ile User'a
zorunlu kılmak yerine soft-link olarak tutmak, "önce sonuç girildi sonra aday kayıt
oldu" senaryosunu kırmadan destekler.

### 2.4 AuditLog (audit/izleme)

```java
@Entity
@Table(name = "audit_logs")
public class AuditLog {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID actorUserId;          // işlemi yapan kullanıcı

    @Column(nullable = false)
    private String actorUsername;      // denormalize — kullanıcı silinse de iz kalır

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AuditAction action;

    @Column(nullable = false)
    private String entityType;         // "Exam", "ExamResult", "User" ...

    private String entityId;

    @Column(columnDefinition = "TEXT")
    private String detail;             // JSON veya kısa açıklama (değişen alanlar vs.)

    @Column(nullable = false)
    private LocalDateTime occurredAt;  // zaman damgası — açıkça set edilir (CreationTimestamp değil, event zamanı önemli)

    private String ipAddress;
}
```

## 3. İlişki Diyagramı (özet)

```
User (role=CANDIDATE) ──tcNo eşleşmesi (soft)──> ExamResult.candidateTcNo
User (role=ADMIN)     ──id──> ExamResult.createdByAdminId (soft)
Exam (1) ────────────< ExamResult (N)   [gerçek FK, ManyToOne]
AuditLog  bağımsız tablo, tüm entity'lerdeki değişiklikleri izler
```

## 4. Neden bu tasarım?

- **Tek User tablosu + role enum**: Spring Security `UserDetailsService` entegrasyonu
  için en doğrudan yol; `@PreAuthorize("hasRole('ADMIN')")` gibi method security
  örneklerini net şekilde göstermeye uygun.
- **TC no ile eşleşme**: Gerçek dünyadaki sınav sonuç sorgulama sistemlerinin
  (ÖSYM vb.) çalışma mantığına benzer, ayrıca "veriyi normalize et ama pratik
  esnekliği kaybetme" dengesini öğretici.
- **ExamResult çoklu kayıt**: Bir aday birden fazla sınava girebilir → aday
  dashboard'da liste halinde (tek satır tasarımı istendiği gibi) gösterilir.
