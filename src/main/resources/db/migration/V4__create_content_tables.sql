CREATE TABLE deck (
    id           varchar(32) PRIMARY KEY,
    display_name varchar(80) NOT NULL,
    status       varchar(16) NOT NULL DEFAULT 'DRAFT'
                 CHECK (status IN ('DRAFT', 'ACTIVE', 'RETIRED')),
    created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_deck_single_active ON deck ((true)) WHERE status = 'ACTIVE';

CREATE TABLE card (
    id      smallint    PRIMARY KEY CHECK (id BETWEEN 0 AND 77),
    code    varchar(32) NOT NULL UNIQUE,
    arcana  varchar(8)  NOT NULL CHECK (arcana IN ('MAJOR', 'MINOR')),
    suit    varchar(12) CHECK (suit IN ('WANDS', 'CUPS', 'SWORDS', 'PENTACLES')),
    rank    smallint    NOT NULL,
    name_en varchar(64) NOT NULL,
    name_vi varchar(64) NOT NULL,
    CHECK (
        (arcana = 'MAJOR' AND suit IS NULL     AND rank BETWEEN 0 AND 21) OR
        (arcana = 'MINOR' AND suit IS NOT NULL AND rank BETWEEN 1 AND 14)
    ),
    UNIQUE NULLS NOT DISTINCT (arcana, suit, rank)
);

CREATE TABLE content_version (
    id           integer     GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    label        varchar(32) NOT NULL UNIQUE,
    status       varchar(16) NOT NULL DEFAULT 'DRAFT'
                 CHECK (status IN ('DRAFT', 'ACTIVE', 'RETIRED')),
    activated_at timestamptz,
    created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_content_version_single_active ON content_version ((true)) WHERE status = 'ACTIVE';

CREATE TABLE card_meaning (
    id                 bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    content_version_id integer     NOT NULL REFERENCES content_version (id),
    card_id            smallint    NOT NULL REFERENCES card (id),
    orientation        varchar(8)  NOT NULL CHECK (orientation IN ('UPRIGHT', 'REVERSED')),
    topic              varchar(24) NOT NULL
                       CHECK (topic IN ('LOVE', 'CAREER', 'FINANCE', 'FAMILY_RELATIONSHIPS', 'SELF', 'GENERAL')),
    keywords           text[]      NOT NULL DEFAULT '{}',
    body               text        NOT NULL,
    status             varchar(12) NOT NULL DEFAULT 'DRAFT'
                       CHECK (status IN ('DRAFT', 'REVIEWED', 'PUBLISHED')),
    drafted_by         varchar(64) NOT NULL,
    reviewed_by        varchar(64),
    reviewed_at        timestamptz,
    published_at       timestamptz,
    review_note        text,
    updated_at         timestamptz NOT NULL DEFAULT now(),
    UNIQUE (content_version_id, card_id, orientation, topic),
    CHECK (status = 'DRAFT' OR (reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL))
);

INSERT INTO deck (id, display_name, status) VALUES ('rws', 'Rider-Waite-Smith', 'ACTIVE');

INSERT INTO card (id, code, arcana, suit, rank, name_en, name_vi) VALUES
    (0, 'THE_FOOL', 'MAJOR', NULL, 0, 'The Fool', 'Chàng Khờ'),
    (1, 'THE_MAGICIAN', 'MAJOR', NULL, 1, 'The Magician', 'Nhà Ảo Thuật'),
    (2, 'THE_HIGH_PRIESTESS', 'MAJOR', NULL, 2, 'The High Priestess', 'Nữ Tư Tế'),
    (3, 'THE_EMPRESS', 'MAJOR', NULL, 3, 'The Empress', 'Nữ Hoàng'),
    (4, 'THE_EMPEROR', 'MAJOR', NULL, 4, 'The Emperor', 'Hoàng Đế'),
    (5, 'THE_HIEROPHANT', 'MAJOR', NULL, 5, 'The Hierophant', 'Giáo Hoàng'),
    (6, 'THE_LOVERS', 'MAJOR', NULL, 6, 'The Lovers', 'Đôi Tình Nhân'),
    (7, 'THE_CHARIOT', 'MAJOR', NULL, 7, 'The Chariot', 'Cỗ Xe'),
    (8, 'STRENGTH', 'MAJOR', NULL, 8, 'Strength', 'Sức Mạnh'),
    (9, 'THE_HERMIT', 'MAJOR', NULL, 9, 'The Hermit', 'Ẩn Sĩ'),
    (10, 'WHEEL_OF_FORTUNE', 'MAJOR', NULL, 10, 'Wheel of Fortune', 'Bánh Xe Vận Mệnh'),
    (11, 'JUSTICE', 'MAJOR', NULL, 11, 'Justice', 'Công Lý'),
    (12, 'THE_HANGED_MAN', 'MAJOR', NULL, 12, 'The Hanged Man', 'Người Treo Ngược'),
    (13, 'DEATH', 'MAJOR', NULL, 13, 'Death', 'Cái Chết'),
    (14, 'TEMPERANCE', 'MAJOR', NULL, 14, 'Temperance', 'Tiết Chế'),
    (15, 'THE_DEVIL', 'MAJOR', NULL, 15, 'The Devil', 'Ác Quỷ'),
    (16, 'THE_TOWER', 'MAJOR', NULL, 16, 'The Tower', 'Tòa Tháp'),
    (17, 'THE_STAR', 'MAJOR', NULL, 17, 'The Star', 'Ngôi Sao'),
    (18, 'THE_MOON', 'MAJOR', NULL, 18, 'The Moon', 'Mặt Trăng'),
    (19, 'THE_SUN', 'MAJOR', NULL, 19, 'The Sun', 'Mặt Trời'),
    (20, 'JUDGEMENT', 'MAJOR', NULL, 20, 'Judgement', 'Phán Xét'),
    (21, 'THE_WORLD', 'MAJOR', NULL, 21, 'The World', 'Thế Giới'),
    (22, 'ACE_OF_WANDS', 'MINOR', 'WANDS', 1, 'Ace of Wands', 'Át Gậy'),
    (23, 'TWO_OF_WANDS', 'MINOR', 'WANDS', 2, 'Two of Wands', 'Hai Gậy'),
    (24, 'THREE_OF_WANDS', 'MINOR', 'WANDS', 3, 'Three of Wands', 'Ba Gậy'),
    (25, 'FOUR_OF_WANDS', 'MINOR', 'WANDS', 4, 'Four of Wands', 'Bốn Gậy'),
    (26, 'FIVE_OF_WANDS', 'MINOR', 'WANDS', 5, 'Five of Wands', 'Năm Gậy'),
    (27, 'SIX_OF_WANDS', 'MINOR', 'WANDS', 6, 'Six of Wands', 'Sáu Gậy'),
    (28, 'SEVEN_OF_WANDS', 'MINOR', 'WANDS', 7, 'Seven of Wands', 'Bảy Gậy'),
    (29, 'EIGHT_OF_WANDS', 'MINOR', 'WANDS', 8, 'Eight of Wands', 'Tám Gậy'),
    (30, 'NINE_OF_WANDS', 'MINOR', 'WANDS', 9, 'Nine of Wands', 'Chín Gậy'),
    (31, 'TEN_OF_WANDS', 'MINOR', 'WANDS', 10, 'Ten of Wands', 'Mười Gậy'),
    (32, 'PAGE_OF_WANDS', 'MINOR', 'WANDS', 11, 'Page of Wands', 'Thị Đồng Gậy'),
    (33, 'KNIGHT_OF_WANDS', 'MINOR', 'WANDS', 12, 'Knight of Wands', 'Hiệp Sĩ Gậy'),
    (34, 'QUEEN_OF_WANDS', 'MINOR', 'WANDS', 13, 'Queen of Wands', 'Nữ Hoàng Gậy'),
    (35, 'KING_OF_WANDS', 'MINOR', 'WANDS', 14, 'King of Wands', 'Vua Gậy'),
    (36, 'ACE_OF_CUPS', 'MINOR', 'CUPS', 1, 'Ace of Cups', 'Át Cốc'),
    (37, 'TWO_OF_CUPS', 'MINOR', 'CUPS', 2, 'Two of Cups', 'Hai Cốc'),
    (38, 'THREE_OF_CUPS', 'MINOR', 'CUPS', 3, 'Three of Cups', 'Ba Cốc'),
    (39, 'FOUR_OF_CUPS', 'MINOR', 'CUPS', 4, 'Four of Cups', 'Bốn Cốc'),
    (40, 'FIVE_OF_CUPS', 'MINOR', 'CUPS', 5, 'Five of Cups', 'Năm Cốc'),
    (41, 'SIX_OF_CUPS', 'MINOR', 'CUPS', 6, 'Six of Cups', 'Sáu Cốc'),
    (42, 'SEVEN_OF_CUPS', 'MINOR', 'CUPS', 7, 'Seven of Cups', 'Bảy Cốc'),
    (43, 'EIGHT_OF_CUPS', 'MINOR', 'CUPS', 8, 'Eight of Cups', 'Tám Cốc'),
    (44, 'NINE_OF_CUPS', 'MINOR', 'CUPS', 9, 'Nine of Cups', 'Chín Cốc'),
    (45, 'TEN_OF_CUPS', 'MINOR', 'CUPS', 10, 'Ten of Cups', 'Mười Cốc'),
    (46, 'PAGE_OF_CUPS', 'MINOR', 'CUPS', 11, 'Page of Cups', 'Thị Đồng Cốc'),
    (47, 'KNIGHT_OF_CUPS', 'MINOR', 'CUPS', 12, 'Knight of Cups', 'Hiệp Sĩ Cốc'),
    (48, 'QUEEN_OF_CUPS', 'MINOR', 'CUPS', 13, 'Queen of Cups', 'Nữ Hoàng Cốc'),
    (49, 'KING_OF_CUPS', 'MINOR', 'CUPS', 14, 'King of Cups', 'Vua Cốc'),
    (50, 'ACE_OF_SWORDS', 'MINOR', 'SWORDS', 1, 'Ace of Swords', 'Át Kiếm'),
    (51, 'TWO_OF_SWORDS', 'MINOR', 'SWORDS', 2, 'Two of Swords', 'Hai Kiếm'),
    (52, 'THREE_OF_SWORDS', 'MINOR', 'SWORDS', 3, 'Three of Swords', 'Ba Kiếm'),
    (53, 'FOUR_OF_SWORDS', 'MINOR', 'SWORDS', 4, 'Four of Swords', 'Bốn Kiếm'),
    (54, 'FIVE_OF_SWORDS', 'MINOR', 'SWORDS', 5, 'Five of Swords', 'Năm Kiếm'),
    (55, 'SIX_OF_SWORDS', 'MINOR', 'SWORDS', 6, 'Six of Swords', 'Sáu Kiếm'),
    (56, 'SEVEN_OF_SWORDS', 'MINOR', 'SWORDS', 7, 'Seven of Swords', 'Bảy Kiếm'),
    (57, 'EIGHT_OF_SWORDS', 'MINOR', 'SWORDS', 8, 'Eight of Swords', 'Tám Kiếm'),
    (58, 'NINE_OF_SWORDS', 'MINOR', 'SWORDS', 9, 'Nine of Swords', 'Chín Kiếm'),
    (59, 'TEN_OF_SWORDS', 'MINOR', 'SWORDS', 10, 'Ten of Swords', 'Mười Kiếm'),
    (60, 'PAGE_OF_SWORDS', 'MINOR', 'SWORDS', 11, 'Page of Swords', 'Thị Đồng Kiếm'),
    (61, 'KNIGHT_OF_SWORDS', 'MINOR', 'SWORDS', 12, 'Knight of Swords', 'Hiệp Sĩ Kiếm'),
    (62, 'QUEEN_OF_SWORDS', 'MINOR', 'SWORDS', 13, 'Queen of Swords', 'Nữ Hoàng Kiếm'),
    (63, 'KING_OF_SWORDS', 'MINOR', 'SWORDS', 14, 'King of Swords', 'Vua Kiếm'),
    (64, 'ACE_OF_PENTACLES', 'MINOR', 'PENTACLES', 1, 'Ace of Pentacles', 'Át Tiền'),
    (65, 'TWO_OF_PENTACLES', 'MINOR', 'PENTACLES', 2, 'Two of Pentacles', 'Hai Tiền'),
    (66, 'THREE_OF_PENTACLES', 'MINOR', 'PENTACLES', 3, 'Three of Pentacles', 'Ba Tiền'),
    (67, 'FOUR_OF_PENTACLES', 'MINOR', 'PENTACLES', 4, 'Four of Pentacles', 'Bốn Tiền'),
    (68, 'FIVE_OF_PENTACLES', 'MINOR', 'PENTACLES', 5, 'Five of Pentacles', 'Năm Tiền'),
    (69, 'SIX_OF_PENTACLES', 'MINOR', 'PENTACLES', 6, 'Six of Pentacles', 'Sáu Tiền'),
    (70, 'SEVEN_OF_PENTACLES', 'MINOR', 'PENTACLES', 7, 'Seven of Pentacles', 'Bảy Tiền'),
    (71, 'EIGHT_OF_PENTACLES', 'MINOR', 'PENTACLES', 8, 'Eight of Pentacles', 'Tám Tiền'),
    (72, 'NINE_OF_PENTACLES', 'MINOR', 'PENTACLES', 9, 'Nine of Pentacles', 'Chín Tiền'),
    (73, 'TEN_OF_PENTACLES', 'MINOR', 'PENTACLES', 10, 'Ten of Pentacles', 'Mười Tiền'),
    (74, 'PAGE_OF_PENTACLES', 'MINOR', 'PENTACLES', 11, 'Page of Pentacles', 'Thị Đồng Tiền'),
    (75, 'KNIGHT_OF_PENTACLES', 'MINOR', 'PENTACLES', 12, 'Knight of Pentacles', 'Hiệp Sĩ Tiền'),
    (76, 'QUEEN_OF_PENTACLES', 'MINOR', 'PENTACLES', 13, 'Queen of Pentacles', 'Nữ Hoàng Tiền'),
    (77, 'KING_OF_PENTACLES', 'MINOR', 'PENTACLES', 14, 'King of Pentacles', 'Vua Tiền');
