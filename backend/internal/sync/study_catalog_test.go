package sync

import (
	"os"
	"reflect"
	"regexp"
	"testing"
)

func TestStudySourceScopesMatchMobileCatalog(t *testing.T) {
	// The backend Docker build can run unit tests without the mobile checkout. Full
	// repository CI additionally verifies this versioned client/server source contract.
	content, err := os.ReadFile("../../../shared/src/commonMain/kotlin/com/example/tafakkurai/learning/domain/IslamicStudyCatalog.kt")
	if os.IsNotExist(err) {
		t.Skip("mobile catalog is not part of the backend-only checkout")
	}
	if err != nil {
		t.Fatal(err)
	}
	catalog := string(content)
	actual := map[string]map[string][]string{"quran_meaning": {}, "hadith": {}, "arabic": {}}
	for _, match := range regexp.MustCompile(`quran\("([^"]+)", "[^"]+", "([^"]+)"`).FindAllStringSubmatch(catalog, -1) {
		actual["quran_meaning"][match[1]] = []string{"quran:" + match[2]}
	}
	for _, match := range regexp.MustCompile(`hadith\("([^"]+)", "[^"]+", "([^"]+)", "([^"]+)"`).FindAllStringSubmatch(catalog, -1) {
		actual["hadith"][match[1]] = []string{"hadith:" + match[2] + ":" + match[3]}
	}
	word := regexp.MustCompile(`word\("([^"]+)"`)
	for _, match := range regexp.MustCompile(`(?s)arabic\("([^"]+)", "[^"]+",(.*?)\)\)`).FindAllStringSubmatch(catalog, -1) {
		for _, item := range word.FindAllStringSubmatch(match[2], -1) {
			actual["arabic"][match[1]] = append(actual["arabic"][match[1]], "arabic:"+item[1])
		}
	}
	if !reflect.DeepEqual(actual, studyScopes) {
		t.Fatal("backend study scopes differ from the mobile source catalog")
	}
}
