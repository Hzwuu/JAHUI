[CmdletBinding()]
param(
    [uri]$BaseUri = 'http://127.0.0.1:5173'
)

$ErrorActionPreference = 'Stop'
if (-not $BaseUri.IsAbsoluteUri -or -not $BaseUri.IsLoopback -or
    $BaseUri.Scheme -notin @('http', 'https') -or
    $BaseUri.AbsolutePath -ne '/' -or $BaseUri.UserInfo -or $BaseUri.Query -or $BaseUri.Fragment) {
    throw 'BaseUri 必须是专用验收服务的回环根地址。'
}

function Invoke-JahuiApi {
    param(
        [string]$Method,
        [string]$Path,
        [hashtable]$Body,
        [string]$Token,
        [int]$ExpectedHttp = 200,
        [int]$ExpectedCode = 0
    )

    $request = @{
        Method = $Method
        Uri = [uri]::new($BaseUri, $Path)
        SkipHttpErrorCheck = $true
        NoProxy = $true
        StatusCodeVariable = 'httpStatus'
        TimeoutSec = 15
        MaximumRedirection = 0
    }
    if ($null -ne $Body) {
        $request.ContentType = 'application/json; charset=utf-8'
        $request.Body = $Body | ConvertTo-Json -Compress
    }
    if ($Token) {
        $request.Headers = @{ Authorization = "Bearer $Token" }
    }

    $response = Invoke-RestMethod @request
    if ($httpStatus -ne $ExpectedHttp -or $null -eq $response.code -or $response.code -ne $ExpectedCode) {
        throw "$Method $Path returned HTTP $httpStatus and code $($response.code); expected $ExpectedHttp/$ExpectedCode"
    }
    return $response.data
}

# 两个账号均为本次生成的虚构数据。脚本只输出断言结果。
$suffix = [guid]::NewGuid().ToString('N').Substring(0, 12)
$ownerName = 'qa_a_' + $suffix
$otherName = 'qa_b_' + $suffix
$password = [guid]::NewGuid().ToString('N')
$owner = Invoke-JahuiApi -Method POST -Path '/api/auth/register' -Body @{ username = $ownerName; password = $password }
if (-not $owner.user.createdAt) { throw '注册响应缺少创建时间' }
$other = Invoke-JahuiApi -Method POST -Path '/api/auth/register' -Body @{ username = $otherName; password = $password }
$null = Invoke-JahuiApi -Method POST -Path '/api/auth/register' -Body @{
    username = 'qa_pw_' + $suffix
    password = '密' * 25
} -ExpectedHttp 400 -ExpectedCode 400
$ownerLogin = Invoke-JahuiApi -Method POST -Path '/api/auth/login' -Body @{ username = $ownerName; password = $password }
if ($ownerLogin.user.id -ne $owner.user.id) { throw '登录后返回的用户不一致' }
'PASS account setup, login and password byte limit'

$spreads = @(Invoke-JahuiApi -Method GET -Path '/api/spreads')
if ('single' -notin $spreads.code -or 'three' -notin $spreads.code) { throw '首版牌阵缺失' }
$null = Invoke-JahuiApi -Method GET -Path '/api/readings' -ExpectedHttp 401 -ExpectedCode 401
$null = Invoke-JahuiApi -Method GET -Path '/api/cards?page=abc' -ExpectedHttp 400 -ExpectedCode 400
'PASS spreads, authentication required and invalid query handling'

$reading = Invoke-JahuiApi -Method POST -Path '/api/readings' -Token $ownerLogin.token -Body @{
    spreadCode = 'three'
    question = '首版验收用虚构问题'
    allowReversed = $false
}
$draws = @($reading.draws)
$codes = @($draws | ForEach-Object { $_.card.code } | Sort-Object -Unique)
if (-not $reading.createdAt -or $draws.Count -ne 3 -or $codes.Count -ne 3 -or
    @($draws | Where-Object { $_.orientation -ne 'UPRIGHT' -or -not $_.meaning }).Count) {
    throw '抽牌结果缺少时间、非三张不同牌，或禁用逆位后返回了非正位'
}
$legacy = Invoke-JahuiApi -Method POST -Path '/api/readings' -Token $ownerLogin.token -Body @{ spreadCode = 'single' }
if (@($legacy.draws).Count -ne 1 -or $legacy.draws[0].orientation -notin @('UPRIGHT', 'REVERSED')) {
    throw '省略逆位字段的兼容行为错误'
}
'PASS draw, persisting timestamp, no duplicates and legacy request'

$history = Invoke-JahuiApi -Method GET -Path '/api/readings' -Token $ownerLogin.token
if ($reading.sessionId -notin $history.records.sessionId) { throw '本人历史缺少新记录' }
$path = '/api/readings/' + $reading.sessionId
$detail = Invoke-JahuiApi -Method GET -Path $path -Token $ownerLogin.token
if ($reading.createdAt -ne $detail.createdAt -or $reading.question -ne $detail.question -or
    (ConvertTo-Json -InputObject $reading.draws -Depth 6 -Compress) -cne
    (ConvertTo-Json -InputObject $detail.draws -Depth 6 -Compress)) {
    throw '重新打开的历史与原结果不一致'
}
$otherHistory = Invoke-JahuiApi -Method GET -Path '/api/readings' -Token $other.token
if ($reading.sessionId -in $otherHistory.records.sessionId) { throw '其他账号不应看到该记录' }
$null = Invoke-JahuiApi -Method GET -Path $path -Token $other.token -ExpectedCode 404
'PASS history restore, owner list and cross-account denial'

$draft = Invoke-JahuiApi -Method POST -Path '/api/readings/manual' -Token $ownerLogin.token -Body @{
    spreadCode = 'three'
    question = '手动选牌验收'
    allowReversed = $false
}
if ($draft.deckSize -ne 78 -or $draft.positions.Count -ne 3 -or
    $draft.PSObject.Properties.Name.Count -ne 3) { throw '草稿应仅返回牌背数量和牌位' }
$finishPath = '/api/readings/manual/' + $draft.draftId + '/finish'
$selection = @{ slots = @(71, 3, 30) }
$null = Invoke-JahuiApi -Method POST -Path $finishPath -Token $other.token -Body $selection -ExpectedCode 404
$null = Invoke-JahuiApi -Method POST -Path $finishPath -Token $ownerLogin.token -Body @{ slots = @(3, 3, 4) } -ExpectedCode 400
$null = Invoke-JahuiApi -Method POST -Path $finishPath -Token $ownerLogin.token -Body @{ slots = @(90, 3, 4) } -ExpectedHttp 400 -ExpectedCode 400
$manual = Invoke-JahuiApi -Method POST -Path $finishPath -Token $ownerLogin.token -Body $selection
$retry = Invoke-JahuiApi -Method POST -Path $finishPath -Token $ownerLogin.token -Body $selection
$null = Invoke-JahuiApi -Method POST -Path $finishPath -Token $ownerLogin.token -Body @{ slots = @(3, 71, 30) } -ExpectedCode 409
$saved = Invoke-JahuiApi -Method GET -Path ("/api/readings/" + $manual.sessionId) -Token $ownerLogin.token
$manualJson = ConvertTo-Json -InputObject $manual.draws -Depth 6 -Compress
if ($retry.sessionId -ne $manual.sessionId -or $saved.sessionId -ne $manual.sessionId -or
    $manualJson -cne (ConvertTo-Json -InputObject $retry.draws -Depth 6 -Compress) -or
    $manualJson -cne (ConvertTo-Json -InputObject $saved.draws -Depth 6 -Compress) -or
    @($manual.draws).Count -ne 3 -or @($manual.draws.card.code | Sort-Object -Unique).Count -ne 3 -or
    @($manual.draws | Where-Object { $_.orientation -ne 'UPRIGHT' }).Count) {
    throw '手动抽牌、提交重试及历史必须还原同一组正位牌'
}
$single = Invoke-JahuiApi -Method POST -Path '/api/readings/manual' -Token $ownerLogin.token -Body @{
    spreadCode = 'single'
}
$singleReading = Invoke-JahuiApi -Method POST -Path ("/api/readings/manual/" + $single.draftId + '/finish') -Token $ownerLogin.token -Body @{
    slots = @(77)
}
if (@($singleReading.draws).Count -ne 1) { throw '单张手动抽牌应返回一张牌' }
'PASS manual deck ownership, invalid picks, retry consistency, upright-only history and single-card draw'
