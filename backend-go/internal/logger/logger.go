package logger

import (
	"io"
	"os"
	"time"

	"github.com/rs/zerolog"
	"github.com/rs/zerolog/log"
)

// Setup menginisialisasi zerolog global logger.
// Di development: pretty-print berwarna ke konsol.
// Di production:  JSON ke stdout (mudah di-ingest ke log aggregator).
func Setup(appEnv string) {
	zerolog.TimeFieldFormat = time.RFC3339

	var output io.Writer
	if appEnv != "production" {
		// Pretty console output untuk development
		output = zerolog.ConsoleWriter{
			Out:        os.Stdout,
			TimeFormat: "15:04:05",
			NoColor:    false,
		}
	} else {
		// JSON structured untuk production (Loki, CloudWatch, dsb.)
		output = os.Stdout
	}

	logger := zerolog.New(output).
		With().
		Timestamp().
		Str("service", "koperasi-go").
		Str("env", appEnv).
		Logger()

	// Set sebagai global logger (log.Info(), log.Error(), dsb.)
	log.Logger = logger

	// Set level: debug di development, info di production
	if appEnv == "production" {
		zerolog.SetGlobalLevel(zerolog.InfoLevel)
	} else {
		zerolog.SetGlobalLevel(zerolog.DebugLevel)
	}
}

// Get mengembalikan global logger untuk dipakai di tempat lain.
func Get() *zerolog.Logger {
	return &log.Logger
}
