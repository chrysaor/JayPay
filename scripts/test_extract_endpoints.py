import os
import subprocess
import sys
import tempfile
import textwrap
import unittest

SCRIPT = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'extract-endpoints.py')


def contract(files):
    with tempfile.TemporaryDirectory() as root:
        for path, source in files.items():
            full = os.path.join(root, path)
            os.makedirs(os.path.dirname(full), exist_ok=True)
            with open(full, 'w', encoding='utf-8') as handle:
                handle.write(textwrap.dedent(source))
        return subprocess.run([sys.executable, SCRIPT, root], capture_output=True, text=True)


def service(name, source):
    return f'services/demo-service/src/main/java/com/demo/web/{name}.java', source


def section(output, heading):
    lines = output.splitlines()
    start = lines.index(heading)
    end = next((i for i in range(start + 1, len(lines)) if lines[i].startswith('#')), len(lines))
    return '\n'.join(lines[start:end])


MEMBERS = service('MemberController', '''
    package com.demo.web;

    import com.demo.shared.Member;
    import java.util.List;
    import java.util.Optional;
    import org.springframework.web.bind.annotation.*;

    @RestController
    @RequestMapping("/members")
    class MemberController {

        @GetMapping
        Page list(@RequestParam Optional<String> search, @RequestParam(defaultValue = "0") int page, @RequestParam String region,
                  @RequestHeader HttpHeaders headers) {
            return null;
        }

        @PostMapping(path = "/{id}")
        Member change(@PathVariable String id, @RequestBody ChangeRequest request) {
            return null;
        }

        @GetMapping("/count")
        long count() {
            return 0;
        }

        @PostMapping("/forget")
        void forget(@RequestBody ChangeRequest request) {
        }

        record Page(List<Member> members, long total) {
            static Page empty() {
                return new Page(List.of(), 0);
            }
        }
    }
''')

CHANGE_REQUEST = service('ChangeRequest', '''
    package com.demo.web;

    import java.math.BigDecimal;
    import lombok.Data;

    @Data
    public class ChangeRequest {
        private static final String IGNORED = "x";
        private String name;
        private boolean isCorp;
        private Boolean isVip;
        private BigDecimal limit;
    }
''')

MEMBER = ('libs/common/src/main/java/com/demo/shared/Member.java', '''
    package com.demo.shared;

    import java.time.Instant;

    public record Member(String id, Status status, Instant joinedAt) {
        public enum Status {
            ACTIVE("a"),
            CLOSED("c");

            Status(String code) {
            }
        }
    }
''')


class FieldsTest(unittest.TestCase):
    def setUp(self):
        self.result = contract(dict([MEMBERS, CHANGE_REQUEST, MEMBER]))
        self.assertEqual(self.result.returncode, 0, self.result.stderr)

    def test_a_response_lists_the_fields_of_nested_records_and_lists(self):
        self.assertEqual(section(self.result.stdout, '### GET `/members`'), textwrap.dedent('''\
            ### GET `/members`

            Query parameters:

            | Name | Type | Required |
            | --- | --- | --- |
            | `page` | `int32` | no |
            | `region` | `string` | yes |
            | `search` | `string` | no |

            Request body: none

            Response body: `object`

            | Field | Type |
            | --- | --- |
            | `members` | `list of object` |
            | `members[].id` | `string` |
            | `members[].joinedAt` | `instant` |
            | `members[].status` | `one of ACTIVE, CLOSED` |
            | `total` | `int64` |
        '''))

    def test_a_lombok_class_names_its_fields_the_way_jackson_writes_them(self):
        self.assertIn(textwrap.dedent('''\
            Request body: `object`

            | Field | Type |
            | --- | --- |
            | `corp` | `boolean` |
            | `isVip` | `boolean` |
            | `limit` | `decimal` |
            | `name` | `string` |
        '''), section(self.result.stdout, '### POST `/members/{id}`'))

    def test_a_scalar_response_and_no_response_are_named(self):
        self.assertIn('Response body: `int64`', section(self.result.stdout, '### GET `/members/count`'))
        self.assertIn('Response body: none', section(self.result.stdout, '### POST `/members/forget`'))

    def test_the_index_still_lists_every_endpoint(self):
        self.assertIn('| demo-service | GET | `/members/count` |', self.result.stdout)
        self.assertIn('4 endpoints.', self.result.stdout)


class UnknownTypeTest(unittest.TestCase):
    def test_a_type_that_cannot_be_resolved_fails_instead_of_being_left_out(self):
        result = contract(dict([service('LostController', '''
            package com.demo.web;

            @RestController
            class LostController {
                @GetMapping("/lost")
                Missing find() {
                    return null;
                }
            }
        ''')]))

        self.assertNotEqual(result.returncode, 0)
        self.assertIn('Missing', result.stderr)


if __name__ == '__main__':
    unittest.main()
