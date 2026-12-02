package model

// ─── Anggota & User Management Admin ─────────────────────────────────────────

type AdminAnggotaDTO struct {
	AnggotaID         int     `json:"anggota_id"`
	UserID            int     `json:"user_id"`
	NamaLengkap       *string `json:"nama_lengkap,omitempty"`
	Username          string  `json:"username"`
	Role              string  `json:"role"`
	Saldo             float64 `json:"saldo"`
	Hutang            float64 `json:"hutang"`
	Shu               float64 `json:"shu"`
	SimpananPokok     float64 `json:"simpanan_pokok"`
	SimpananWajib     float64 `json:"simpanan_wajib"`
	StatusKeanggotaan string  `json:"status_keanggotaan"`
	TanggalKeluar     *string `json:"tanggal_keluar,omitempty"`
}

type SettlementPreviewDTO struct {
	AnggotaID          int      `json:"anggota_id"`
	UserID             *int     `json:"user_id,omitempty"`
	NamaLengkap        *string  `json:"nama_lengkap,omitempty"`
	StatusKeanggotaan  string   `json:"status_keanggotaan"`
	SimpananPokok      float64  `json:"simpanan_pokok"`
	SimpananWajib      float64  `json:"simpanan_wajib"`
	Saldo              float64  `json:"saldo"`
	Shu                float64  `json:"shu"`
	Hutang             float64  `json:"hutang"`
	TotalHak           float64  `json:"total_hak"`
	TotalKewajiban     float64  `json:"total_kewajiban"`
	PencairanBersih    float64  `json:"pencairan_bersih"`
	KekuranganBayar    float64  `json:"kekurangan_bayar"`
	PendingTransaksi   int      `json:"pending_transaksi"`
	PendingTarikTunai  int      `json:"pending_tarik_tunai"`
	PendingBayarHutang int      `json:"pending_bayar_hutang"`
	CanProcess         bool     `json:"can_process"`
	Blockers           []string `json:"blockers"`
}

type ProsesAnggotaKeluarRequest struct {
	AnggotaID       int     `json:"anggota_id" binding:"required"`
	MetodePencairan string  `json:"metode_pencairan"`
	Alasan          *string `json:"alasan,omitempty"`
}

type RiwayatAnggotaKeluarDTO struct {
	KeluarID            int     `json:"keluar_id"`
	AnggotaID           int     `json:"anggota_id"`
	UserID              *int    `json:"user_id,omitempty"`
	NamaLengkap         *string `json:"nama_lengkap,omitempty"`
	SimpananPokok       float64 `json:"simpanan_pokok"`
	SimpananWajib       float64 `json:"simpanan_wajib"`
	Saldo               float64 `json:"saldo"`
	Shu                 float64 `json:"shu"`
	Hutang              float64 `json:"hutang"`
	TotalHak            float64 `json:"total_hak"`
	TotalKewajiban      float64 `json:"total_kewajiban"`
	PencairanBersih     float64 `json:"pencairan_bersih"`
	MetodePencairan     string  `json:"metode_pencairan"`
	Alasan              *string `json:"alasan,omitempty"`
	ProcessedByUsername string  `json:"processed_by_username"`
	CashAdjustmentID    *int    `json:"cash_adjustment_id,omitempty"`
	CreatedAt           *string `json:"created_at,omitempty"`
}

type AdminAnggotaListResponse struct {
	Success bool              `json:"success"`
	Data    []AdminAnggotaDTO `json:"data"`
}

type TambahUserRequest struct {
	Username    string  `json:"username" binding:"required"`
	Password    string  `json:"password" binding:"required"`
	Role        string  `json:"role" binding:"required"`
	NamaLengkap *string `json:"nama_lengkap,omitempty"`
}

type UpdateUserRequest struct {
	UserID      int     `json:"user_id" binding:"required"`
	Username    string  `json:"username" binding:"required"`
	Role        *string `json:"role,omitempty"`
	Password    *string `json:"password,omitempty"`
	NamaLengkap *string `json:"nama_lengkap,omitempty"`
}

type ResetPasswordUserRequest struct {
	UserID       int    `json:"user_id" binding:"required"`
	PasswordBaru string `json:"password_baru" binding:"required,min=6"`
}

type HapusUserRequest struct {
	UserID int `json:"user_id" binding:"required"`
}

// ─── Jabatan Management Admin ────────────────────────────────────────────────

type JabatanItemDTO struct {
	JabatanID      int     `json:"jabatan_id"`
	UserID         int     `json:"user_id"`
	Username       string  `json:"username"`
	NamaLengkap    string  `json:"nama_lengkap"`
	Role           string  `json:"role"`
	Status         string  `json:"status"`
	Catatan        *string `json:"catatan,omitempty"`
	AssignedAt     *string `json:"assigned_at,omitempty"`
	RevokedAt      *string `json:"revoked_at,omitempty"`
	DitugaskanOleh string  `json:"ditugaskan_oleh"`
}

type JabatanSummaryDTO struct {
	AdminAktif    int `json:"admin_aktif"`
	KasirAktif    int `json:"kasir_aktif"`
	PengurusAktif int `json:"pengurus_aktif"`
	TotalRiwayat  int `json:"total_riwayat"`
	TotalNonaktif int `json:"total_nonaktif"`
}

type JabatanListResponse struct {
	Success bool               `json:"success"`
	Data    []JabatanItemDTO   `json:"data"`
	Summary *JabatanSummaryDTO `json:"summary,omitempty"`
}

type AssignJabatanRequest struct {
	UserID  int     `json:"user_id" binding:"required"`
	Role    string  `json:"role" binding:"required"`
	Catatan *string `json:"catatan,omitempty"`
}

type RevokeJabatanRequest struct {
	JabatanID int     `json:"jabatan_id" binding:"required"`
	Alasan    *string `json:"alasan,omitempty"`
}

// ─── API Keys Management ─────────────────────────────────────────────────────

type ApiKeyItemDTO struct {
	ID             int      `json:"id"`
	Name           string   `json:"name"`
	Key            string   `json:"key"`
	MaskedSecret   *string  `json:"masked_secret,omitempty"`
	Secret         *string  `json:"secret,omitempty"`
	Permissions    []string `json:"permissions"`
	AllowedOrigins string   `json:"allowed_origins"`
	IsActive       bool     `json:"is_active"`
	LastUsedAt     *string  `json:"last_used_at"`
	ExpiresAt      *string  `json:"expires_at"`
	IsExpired      bool     `json:"is_expired"`
	CreatedBy      string   `json:"created_by"`
	CreatedAt      *string  `json:"created_at"`
}

type ApiKeyListResponse struct {
	Success    bool            `json:"success"`
	Status     string          `json:"status"`
	Data       []ApiKeyItemDTO `json:"data"`
	Total      int             `json:"total"`
	GatewayURL string          `json:"gateway_url"`
}

type CreateApiKeyRequest struct {
	Name           string   `json:"name" binding:"required,max=100"`
	Permissions    []string `json:"permissions,omitempty"`
	AllowedOrigins *string  `json:"allowed_origins,omitempty"`
	ExpiresInDays  *int     `json:"expires_in_days,omitempty"`
}

type CreateApiKeyResponse struct {
	Success bool           `json:"success"`
	Status  string         `json:"status"`
	Message string         `json:"message"`
	Data    *ApiKeyItemDTO `json:"data,omitempty"`
}

type ToggleApiKeyDataDTO struct {
	ID       int    `json:"id"`
	Name     string `json:"name"`
	IsActive bool   `json:"is_active"`
}

type ToggleApiKeyResponse struct {
	Success bool                 `json:"success"`
	Status  string               `json:"status"`
	Message string               `json:"message"`
	Data    *ToggleApiKeyDataDTO `json:"data,omitempty"`
}

type DeleteApiKeyResponse struct {
	Success bool   `json:"success"`
	Status  string `json:"status"`
	Message string `json:"message"`
}
