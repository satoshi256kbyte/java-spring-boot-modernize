-- 部署データ
INSERT INTO departments (id, name) VALUES
(1, '営業部'),
(2, '開発部'),
(3, '人事部'),
(4, '経理部'),
(5, '総務部');

-- 社員データ
INSERT INTO employees (name, email, department_id, hire_date, years_of_service, status) VALUES
('田中 太郎', 'tanaka.taro@example.com', 1, '2015-04-01', 10, 'ACTIVE'),
('佐藤 花子', 'sato.hanako@example.com', 2, '2017-04-01', 8, 'ACTIVE'),
('鈴木 一郎', 'suzuki.ichiro@example.com', 2, '2018-10-01', 7, 'ACTIVE'),
('高橋 美咲', 'takahashi.misaki@example.com', 3, '2019-04-01', 6, 'ACTIVE'),
('伊藤 健太', 'ito.kenta@example.com', 1, '2016-07-01', 9, 'ACTIVE'),
('渡辺 直美', 'watanabe.naomi@example.com', 4, '2020-04-01', 5, 'ACTIVE'),
('山本 大輔', 'yamamoto.daisuke@example.com', 2, '2019-10-01', 6, 'ACTIVE'),
('中村 さくら', 'nakamura.sakura@example.com', 5, '2021-04-01', 4, 'ACTIVE'),
('小林 勇気', 'kobayashi.yuki@example.com', 1, '2020-10-01', 5, 'ACTIVE'),
('加藤 優子', 'kato.yuko@example.com', 3, '2018-04-01', 7, 'ACTIVE'),
('吉田 翔太', 'yoshida.shota@example.com', 2, '2022-04-01', 3, 'ACTIVE'),
('山田 真理', 'yamada.mari@example.com', 4, '2017-10-01', 8, 'ACTIVE'),
('松本 龍之介', 'matsumoto.ryunosuke@example.com', 5, '2023-04-01', 2, 'ACTIVE'),
('井上 あゆみ', 'inoue.ayumi@example.com', 1, '2021-10-01', 4, 'ACTIVE'),
('木村 拓也', 'kimura.takuya@example.com', 2, '2016-04-01', 9, 'ACTIVE'),
('林 美穂', 'hayashi.miho@example.com', 3, '2022-10-01', 3, 'ACTIVE'),
('斎藤 健', 'saito.ken@example.com', 4, '2019-04-01', 6, 'ACTIVE'),
('清水 恵子', 'shimizu.keiko@example.com', 5, '2020-04-01', 5, 'ACTIVE'),
('前田 誠', 'maeda.makoto@example.com', 1, '2023-10-01', 1, 'ACTIVE'),
('藤田 愛', 'fujita.ai@example.com', 2, '2014-04-01', 11, 'INACTIVE');
