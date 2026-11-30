#!/usr/bin/env python3
import os
import re
import sys
from dataclasses import dataclass, field
from typing import NamedTuple

MAPPING = re.compile(r'@(Get|Post|Put|Delete|Patch|Request)Mapping\s*(\((?P<args>[^)]*)\))?')
CONTROLLER = re.compile(r'@(RestController|Controller)\b')
DECLARATION = re.compile(r'(?<![\w.@])(class|record|enum|interface)\s+(\w+)')
METHOD = re.compile(r'\s*(?:@\w+(?:\s*\([^()]*\))?\s*)*(?P<head>[^;{}()=@]*?)(?P<name>\w+)\s*\(')
GETTER = re.compile(r'\bpublic\s+(?!static\b)(?:final\s+)?(?P<type>[\w.<>,?\[\] ]+?)\s+(?:get|is)(?P<suffix>[A-Z]\w*)\s*\(\s*\)\s*$')
ANNOTATION = re.compile(r'@(\w+)(?:\s*\((?P<args>[^()]*)\))?')
STRING = re.compile(r'"([^"]*)"')
METHOD_ARG = re.compile(r'RequestMethod\.(\w+)')
MODIFIERS = {'public', 'protected', 'private', 'static', 'final', 'abstract', 'synchronized', 'default', 'transient', 'volatile'}
SKIPPED_DIRS = {'build', 'out', 'node_modules'}
SCALARS = {
    'String': 'string',
    'boolean': 'boolean', 'Boolean': 'boolean',
    'int': 'int32', 'Integer': 'int32',
    'long': 'int64', 'Long': 'int64',
    'BigDecimal': 'decimal',
    'Instant': 'instant',
}
UNWRAPPED = {'Optional', 'ResponseEntity'}
LISTS = {'List', 'Set', 'Collection'}
LOMBOK_GETTERS = {'Getter', 'Data', 'Value'}
LEGEND = '''| Type | In JSON |
| --- | --- |
| `string` | a string |
| `boolean` | `true` or `false` |
| `int32` | an integer from -2147483648 to 2147483647 |
| `int64` | an integer from -9223372036854775808 to 9223372036854775807 |
| `decimal` | a number, read without rounding |
| `instant` | a string with a UTC time in ISO 8601 and 0, 3, 6 or 9 digits of fraction, such as `2026-11-30T09:15:00.123456Z` |
| `one of A, B` | a string that is one of the names |
| `object` | an object, with its fields in the rows that follow as `name.field` |
| `list of T` | an array of T, with the fields of its items as `name[].field` |'''


class ContractError(Exception):
    pass


class ListOf(NamedTuple):
    item: object

    def name(self):
        return f'list of {type_name(self.item)}'


class OneOf(NamedTuple):
    values: tuple

    def name(self):
        return 'one of ' + ', '.join(self.values)


class ObjectOf(NamedTuple):
    fields: tuple

    def name(self):
        return 'object'


def type_name(shape):
    return shape if isinstance(shape, str) else shape.name()


def rows(shape, prefix=''):
    if isinstance(shape, ListOf):
        yield from rows(shape.item, prefix + '[]')
    elif isinstance(shape, ObjectOf):
        for name, child in shape.fields:
            path = f'{prefix}.{name}' if prefix else name
            yield path, type_name(child)
            yield from rows(child, path)


@dataclass
class Unit:
    path: str
    module: str
    package: str
    imports: dict
    wildcards: list


@dataclass
class Declaration:
    kind: str
    name: str
    qualified: str
    start: int
    annotations: set
    header: str
    body: str
    unit: Unit
    outer: 'Declaration | None'
    members: dict = field(default_factory=dict)


class Endpoint(NamedTuple):
    service: str
    method: str
    path: str
    query: tuple
    request: object
    response: object


def mask(source):
    out = list(source)
    i = 0
    while i < len(source):
        if source.startswith('//', i):
            start, end = i, source.find('\n', i)
        elif source.startswith('/*', i):
            start, end = i, source.find('*/', i) + 2
        elif source.startswith('"""', i):
            start, end = i + 3, source.find('"""', i + 3)
        elif source[i] in '"\'':
            start = end = i + 1
            while source[end] != source[i]:
                end += 2 if source[end] == '\\' else 1
        else:
            i += 1
            continue
        end = len(source) if end < start else end
        for k in range(start, end):
            if out[k] != '\n':
                out[k] = ' '
        i = end + 1
    return ''.join(out)


def closing(text, start):
    opener = text[start]
    closer = {'(': ')', '{': '}', '<': '>'}[opener]
    depth = 0
    for i in range(start, len(text)):
        depth += (text[i] == opener) - (text[i] == closer)
        if depth == 0:
            return i
    raise ContractError(f'no closing {closer} for the {opener} at {start}')


def split_top(text, separator=','):
    depth, start = 0, 0
    for i, char in enumerate(text):
        if char in '<({':
            depth += 1
        elif char in '>)}':
            depth -= 1
        elif char == separator and depth == 0:
            yield start, i
            start = i + 1
    if text[start:].strip():
        yield start, len(text)


def members(body):
    start, segments, i = 0, [], 0
    while i < len(body):
        if body[i] == '{':
            end = closing(body, i)
            segments.append((body[start:i].strip(), True))
            i = start = end + 1
            continue
        if body[i] == ';':
            segments.append((body[start:i].strip(), False))
            start = i + 1
        i += 1
    return segments


def parse_unit(path, module, text):
    package = re.search(r'\bpackage\s+([\w.]+)\s*;', text)
    imports = re.findall(r'\bimport\s+(?!static\b)([\w.]+?)(\.\*)?\s*;', text)
    unit = Unit(path, module, package.group(1) if package else '',
                {name.rsplit('.', 1)[-1]: name for name, star in imports if not star},
                [name for name, star in imports if star])
    found = []
    for match in DECLARATION.finditer(text):
        opening = text.index('{', match.end())
        end = closing(text, opening)
        boundary = max(text.rfind(c, 0, match.start()) for c in ';{}')
        outer = next((d for d, _, d_end in reversed(found) if d.start < match.start() < d_end), None)
        qualified = f'{outer.qualified if outer else unit.package}.{match.group(2)}'
        declaration = Declaration(match.group(1), match.group(2), qualified, match.start(),
                                  {a.group(1) for a in ANNOTATION.finditer(text[boundary + 1:match.start()])},
                                  text[match.end():opening], text[opening + 1:end], unit, outer)
        if outer:
            outer.members[declaration.name] = declaration
        found.append((declaration, opening, end))
    return [d for d, _, _ in found]


def parse_type(text):
    text = ANNOTATION.sub('', text).strip()
    if text.endswith('[]'):
        return 'List', (parse_type(text[:-2]),)
    if '<' not in text:
        return text, ()
    inner = text[text.index('<') + 1:text.rindex('>')]
    return text[:text.index('<')].strip(), tuple(parse_type(inner[s:e]) for s, e in split_top(inner))


class Resolver:
    def __init__(self, index):
        self.index = index

    def lookup(self, name, scope):
        declaration = scope
        while declaration:
            if declaration.name == name:
                return declaration
            if name in declaration.members:
                return declaration.members[name]
            declaration = declaration.outer
        unit = scope.unit
        candidates = [unit.imports.get(name), f'{unit.package}.{name}'] + [f'{w}.{name}' for w in unit.wildcards]
        return next((self.index[c] for c in candidates if c in self.index), None)

    def resolve(self, name, scope):
        if name in self.index:
            return self.index[name]
        first, *rest = name.split('.')
        declaration = self.lookup(first, scope)
        for part in rest:
            declaration = declaration.members.get(part) if declaration else None
        return declaration

    def shape(self, parsed, scope, seen=()):
        base, args = parsed
        declaration = self.resolve(base, scope)
        simple = base.rsplit('.', 1)[-1]
        if declaration:
            if declaration.qualified in seen:
                raise ContractError(f'{scope.unit.path}: {base} contains itself')
            return self.declared(declaration, seen + (declaration.qualified,))
        if simple in SCALARS and not args:
            return SCALARS[simple]
        if simple in UNWRAPPED and len(args) == 1:
            return self.shape(args[0], scope, seen)
        if simple in LISTS and len(args) == 1:
            return ListOf(self.shape(args[0], scope, seen))
        raise ContractError(f'{scope.unit.path}: cannot resolve the type {base} in {scope.name}')

    def declared(self, declaration, seen):
        where = f'{declaration.unit.path}: {declaration.name}'
        if declaration.kind == 'enum':
            constants = members(declaration.body + ';')[0][0]
            return OneOf(tuple(re.match(r'\s*(\w+)', constants[s:e]).group(1) for s, e in split_top(constants)))
        if declaration.kind == 'interface' or declaration.header.lstrip().startswith('<'):
            raise ContractError(f'{where} is an interface or a generic type, which the contract cannot describe')
        properties = {}
        if declaration.kind == 'record':
            header = declaration.header
            opening = header.index('(')
            components = header[opening + 1:closing(header, opening)]
            for s, e in split_top(components):
                kind, name = ANNOTATION.sub('', components[s:e]).strip().rsplit(None, 1)
                properties[name] = kind
        else:
            if re.search(r'\bextends\b', declaration.header):
                raise ContractError(f'{where} extends another class, which the contract cannot describe')
            properties.update(self.fields(declaration, where))
        for text, is_block in members(declaration.body):
            getter = GETTER.search(text) if is_block else None
            if getter:
                properties[jackson_name(getter.group('suffix'), where)] = getter.group('type')
        if not properties:
            raise ContractError(f'{where} has no field that Jackson reads')
        return ObjectOf(tuple(sorted((name, self.shape(parse_type(kind), declaration, seen))
                                     for name, kind in properties.items())))

    def fields(self, declaration, where):
        for text, is_block in members(declaration.body):
            declared = ANNOTATION.sub('', text).split('=')[0]
            if is_block or not declared.strip() or '(' in declared:
                continue
            annotations = {a.group(1) for a in ANNOTATION.finditer(text)}
            words = declared.split()
            modifiers = {w for w in words if w in MODIFIERS}
            kind, name = ' '.join(w for w in words if w not in MODIFIERS).rsplit(None, 1)
            if 'static' in modifiers:
                continue
            if (declaration.annotations | annotations) & LOMBOK_GETTERS:
                boolean_is = kind == 'boolean' and re.fullmatch(r'is[A-Z]\w*', name)
                yield jackson_name(name[2:] if boolean_is else name[0].upper() + name[1:], where), kind
            elif 'public' in modifiers:
                yield name, kind


def jackson_name(suffix, where):
    if len(suffix) > 1 and suffix[1].isupper():
        raise ContractError(f'{where}: {suffix} starts with two capitals, and the contract does not guess how Jackson names it')
    return suffix[0].lower() + suffix[1:]


def mapping_paths(args):
    if not args:
        return ['']
    named = re.search(r'\b(path|value)\s*=\s*(\{[^}]*\}|"[^"]*")', args)
    source = named.group(2) if named else args.split('method')[0]
    return STRING.findall(source) or ['']


def parameters(source, text, opening, resolver, scope):
    end = closing(text, opening)
    original, masked = source[opening + 1:end], text[opening + 1:end]
    query, request = [], None
    for s, e in split_top(masked):
        parameter = original[s:e]
        annotations = {a.group(1): a.group('args') or '' for a in ANNOTATION.finditer(parameter)}
        kind, name = ' '.join(w for w in ANNOTATION.sub('', parameter).split() if w != 'final').rsplit(None, 1)
        if 'RequestBody' in annotations:
            request = resolver.shape(parse_type(kind), scope)
        elif 'RequestParam' in annotations:
            args = annotations['RequestParam']
            named = re.search(r'\b(?:name|value)\s*=\s*"([^"]*)"', args) or re.match(r'\s*"([^"]*)"', args)
            parsed = parse_type(kind)
            required = parsed[0] != 'Optional' and 'defaultValue' not in args and not re.search(r'\brequired\s*=\s*false', args)
            query.append((named.group(1) if named else name, type_name(resolver.shape(parsed, scope)), required))
        elif not annotations.keys() & {'PathVariable', 'RequestHeader'}:
            raise ContractError(f'{scope.unit.path}: the parameter {name} of {scope.name} is neither a path variable, a header, a query parameter nor the body')
    return tuple(sorted(query)), request


def endpoints(source, text, controller, resolver):
    prefixes = ['']
    found = []
    for match in MAPPING.finditer(text):
        kind = match.group(1)
        args = source[match.start('args'):match.end('args')] if match.group('args') is not None else None
        if match.start() < controller.start:
            if kind == 'Request':
                prefixes = mapping_paths(args)
            continue
        method = METHOD.match(text, match.end())
        query, request = parameters(source, text, method.end() - 1, resolver, controller)
        returned = ' '.join(w for w in method.group('head').split() if w not in MODIFIERS)
        response = None if returned == 'void' else resolver.shape(parse_type(returned), controller)
        methods = [kind.upper()] if kind != 'Request' else (METHOD_ARG.findall(args or '') or ['ANY'])
        for prefix in prefixes:
            for path in mapping_paths(args):
                for verb in methods:
                    url = '/' + '/'.join(p for p in (prefix + '/' + path).split('/') if p)
                    found.append((verb, url, query, request, response))
    return found


def module_of(path):
    parts = path.split(os.sep)
    return parts[parts.index('src') - 1], 'libs' in parts[:parts.index('src')]


def collect(root):
    units = []
    for directory, subdirs, files in os.walk(root):
        subdirs[:] = sorted(d for d in subdirs if not d.startswith('.') and d not in SKIPPED_DIRS)
        if f'{os.sep}src{os.sep}main{os.sep}java' not in directory + os.sep:
            continue
        for name in sorted(files):
            if name.endswith('.java'):
                path = os.path.join(directory, name)
                with open(path, encoding='utf-8') as handle:
                    source = handle.read()
                relative = os.path.relpath(path, root)
                module, is_lib = module_of(relative)
                text = mask(source)
                units.append((module, is_lib, source, text, parse_unit(relative, module, text)))
    shared = {d.qualified: d for _, is_lib, _, _, ds in units if is_lib for d in ds}
    found = {}
    for module, _, source, text, declarations in units:
        controller = next((d for d in declarations if d.annotations & {'RestController', 'Controller'}), None)
        if not CONTROLLER.search(text) or controller is None:
            continue
        own = {d.qualified: d for m, _, _, _, ds in units if m == module for d in ds}
        resolver = Resolver({**shared, **own})
        for verb, url, query, request, response in endpoints(source, text, controller, resolver):
            found.setdefault((module, verb, url), Endpoint(module, verb, url, query, request, response))
    return [found[key] for key in sorted(found)]


def body(label, shape):
    if shape is None:
        return [f'{label} body: none', '']
    lines = [f'{label} body: `{type_name(shape)}`', '']
    fields = list(rows(shape))
    if fields:
        lines += ['| Field | Type |', '| --- | --- |'] + [f'| `{path}` | `{kind}` |' for path, kind in fields] + ['']
    return lines


def render(endpoints):
    lines = [
        '# API contract',
        '',
        'Generated by `make contract` from the controllers in `backend/`, and checked by the `contract` step of `make verify`. '
        'It lists every HTTP endpoint with its query parameters and the fields of its request and response bodies, as a caller sees them in JSON. '
        'The names in braces in a path are path variables.',
        '',
        LEGEND,
        '',
        'The contract does not say which fields may be missing or null, and it leaves out status codes, error bodies and headers.',
        '',
        '| Service | Method | Path |',
        '| --- | --- | --- |',
    ]
    lines += [f'| {e.service} | {e.method} | `{e.path}` |' for e in endpoints]
    lines += ['', f'{len(endpoints)} endpoints.']
    service = None
    for e in endpoints:
        if e.service != service:
            service = e.service
            lines += ['', f'## {service}']
        lines += ['', f'### {e.method} `{e.path}`', '']
        if e.query:
            lines += ['Query parameters:', '', '| Name | Type | Required |', '| --- | --- | --- |']
            lines += [f'| `{name}` | `{kind}` | {"yes" if required else "no"} |' for name, kind, required in e.query] + ['']
        lines += body('Request', e.request) + body('Response', e.response)
        while lines[-1] == '':
            lines.pop()
    return '\n'.join(lines) + '\n'


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    try:
        sys.stdout.write(render(collect(root)))
    except ContractError as error:
        sys.exit(f'extract-endpoints: {error}')


if __name__ == '__main__':
    main()
