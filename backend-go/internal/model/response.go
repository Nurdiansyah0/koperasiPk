package model

// Response standar — kompatibel dengan Android Retrofit DTOs

type LoginResponse struct {
	Success bool                `json:"success"`
	Message string              `json:"message"`
	Error   *string             `json:"error,omitempty"`
	Errors  map[string][]string `json:"errors,omitempty"`
	Token   *string             `json:"token,omitempty"`
	User    *UserDTO            `json:"user,omitempty"`
}

type MeResponse struct {
	Success bool     `json:"success"`
	Message string   `json:"message"`
	User    *UserDTO `json:"user,omitempty"`
}

type BasicResponse struct {
	Success bool                `json:"success"`
	Message string              `json:"message"`
	Error   *string             `json:"error,omitempty"`
	Errors  map[string][]string `json:"errors,omitempty"`
}

func ErrResponse(message string) BasicResponse {
	return BasicResponse{Success: false, Message: message}
}

func ValidationErrResponse(message string, errors map[string][]string) BasicResponse {
	return BasicResponse{Success: false, Message: message, Errors: errors}
}

func OkResponse(message string) BasicResponse {
	return BasicResponse{Success: true, Message: message}
}
